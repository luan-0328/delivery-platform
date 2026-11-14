package com.delivery.merchant.service.impl;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.delivery.api.merchant.dto.GoodsSnapshotDTO;
import com.delivery.api.merchant.dto.StockItemDTO;
import com.delivery.api.merchant.dto.StockTccDTO;
import com.delivery.api.merchant.enums.MerchantErrorCode;
import com.delivery.common.core.enums.StockChangeType;
import com.delivery.common.core.exception.BizException;
import com.delivery.common.core.exception.CommonErrorCode;
import com.delivery.common.mq.message.StockDeductMsg;
import com.delivery.common.mq.message.StockRestoreMsg;
import com.delivery.merchant.entity.Goods;
import com.delivery.merchant.entity.StockLog;
import com.delivery.merchant.mapper.GoodsMapper;
import com.delivery.merchant.mapper.StockLogMapper;
import com.delivery.merchant.service.StockService;
import com.delivery.merchant.support.StockRedisSupport;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 见 {@link StockService} 的说明。
 * <p>
 * <b>落库和回补的并发</b>：同一个订单的扣减消息和回补消息在两个队列里，可能同时被消费，也可能回补先到（扣减消息发送失败、
 * 定时任务过一会儿才重发）。两个方法都先 {@link GoodsMapper#selectForUpdate} 锁住这几行商品，再查流水做判断，
 * 所以同一个订单的两种消息一定是一个处理完、另一个才开始，判断不会看错。
 * <p>
 * 事务隔离级别用 READ COMMITTED：拿到行锁之后查流水，要看到另一个事务<b>刚提交</b>的流水。
 * MySQL 默认的可重复读也能看到（快照在第一次普通查询时才建立，那时锁已经拿到了），但这个前提太隐蔽，显式写成 RC 更直观。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StockServiceImpl implements StockService {

    private static final int STATUS_ON = 1;

    private final GoodsMapper goodsMapper;
    private final StockLogMapper stockLogMapper;
    private final StockRedisSupport stockRedis;

    // ======================== 6.2.3 / 6.2.4 下单预扣（TCC 的 Try / Cancel） ========================

    /**
     * <ol>
     *     <li>goodsId 不能重复（order-service 已经校验过，这里兜底）：重复的话 Lua 里同一个商品会被判断、扣减两次；</li>
     *     <li>商品校验：不存在 20003、不是这个商户的 20007、已下架 20004；</li>
     *     <li>还没进 Redis 的商品用 MySQL 的库存加载（已有的不覆盖）；</li>
     *     <li>Lua 预扣：全部够才扣，同时写在途记录、状态 T。不够 → 20005；</li>
     *     <li>返回快照，顺序和请求的 items 一致。单价以数据库为准，order-service 用它算金额。</li>
     * </ol>
     * 不加 @Transactional：这里对 MySQL 只读，写的只有 Redis（一段 Lua，本身原子）。
     */
    @Override
    public List<GoodsSnapshotDTO> tryStock(StockTccDTO dto) {
        List<StockItemDTO> items = dto.getItems();

        // 1. 去重
        Set<Long> goodsIds = new HashSet<>();
        for (StockItemDTO item : items) {
            if (!goodsIds.add(item.getGoodsId())) {
                throw new BizException(CommonErrorCode.BAD_REQUEST, "商品不能重复：" + item.getGoodsId());
            }
        }

        // 2. 一次查出所有商品，逐个校验
        Map<Long, Goods> goodsMap = new HashMap<>();
        for (Goods goods : goodsMapper.selectByIds(goodsIds)) {
            goodsMap.put(goods.getId(), goods);
        }
        for (StockItemDTO item : items) {
            Goods goods = goodsMap.get(item.getGoodsId());
            if (goods == null) {
                throw new BizException(MerchantErrorCode.GOODS_NOT_FOUND);
            }
            if (!dto.getMerchantId().equals(goods.getMerchantId())) {
                throw new BizException(MerchantErrorCode.GOODS_NOT_BELONG);
            }
            if (!Integer.valueOf(STATUS_ON).equals(goods.getStatus())) {
                throw new BizException(MerchantErrorCode.GOODS_OFF_SHELF, "商品已下架：" + goods.getName());
            }
        }

        // 3. 加载
        stockRedis.loadIfAbsent(dto.getMerchantId(), goodsMap.values());

        // 4. 预扣
        long code = stockRedis.tryDeduct(dto.getOrderId(), dto.getMerchantId(), toRedisItems(items));
        if (code > 0) {
            Goods shortGoods = goodsMap.get(items.get((int) code - 1).getGoodsId());
            throw new BizException(MerchantErrorCode.STOCK_NOT_ENOUGH, "商品库存不足：" + shortGoods.getName());
        }
        if (code == StockRedisSupport.TRY_REJECTED) {
            // 调用方早就超时放弃、Cancel 过了，它已经不在等这个结果，返回什么都行；关键是没有扣
            log.warn("Try 晚于 Cancel 到达，拒绝预扣（防悬挂）orderId={}", dto.getOrderId());
            throw new BizException(CommonErrorCode.SYSTEM_ERROR, "这笔预扣已取消");
        }
        if (code < 0) {
            // 第 3 步刚加载过，正常不会走到这里；只可能是这几毫秒里 Redis 被清空了
            log.error("预扣时库存未加载 orderId={} merchantId={} code={}", dto.getOrderId(), dto.getMerchantId(), code);
            throw new BizException(CommonErrorCode.SYSTEM_ERROR);
        }

        // 5. 快照
        List<GoodsSnapshotDTO> snapshots = new ArrayList<>(items.size());
        for (StockItemDTO item : items) {
            Goods goods = goodsMap.get(item.getGoodsId());
            GoodsSnapshotDTO snapshot = new GoodsSnapshotDTO();
            snapshot.setGoodsId(goods.getId());
            snapshot.setGoodsName(goods.getName());
            snapshot.setPrice(goods.getPrice());
            snapshot.setQuantity(item.getQuantity());
            snapshots.add(snapshot);
        }
        return snapshots;
    }

    @Override
    public boolean cancelStock(StockTccDTO dto) {
        long result = stockRedis.cancel(dto.getOrderId(), dto.getMerchantId(), toRedisItems(dto.getItems()));
        if (result == 1) {
            log.info("预扣已取消，库存已还回 orderId={}", dto.getOrderId());
            return true;
        }
        if (result < 0) {
            // 在途记录已经被 Confirm 删掉了，说明订单其实建成了，调用方却来 Cancel：库存不能还，留日志排查
            log.error("预扣已确认，拒绝取消 orderId={}", dto.getOrderId());
        } else {
            log.info("预扣不用还（重复取消或空回滚）orderId={}", dto.getOrderId());
        }
        return false;
    }

    private List<StockRedisSupport.Item> toRedisItems(List<StockItemDTO> items) {
        List<StockRedisSupport.Item> list = new ArrayList<>(items.size());
        for (StockItemDTO item : items) {
            list.add(new StockRedisSupport.Item(item.getGoodsId(), item.getQuantity()));
        }
        return list;
    }

    // ======================== 7.8 落库扣减 ========================

    /**
     * <ol>
     *     <li>锁住商品行；</li>
     *     <li>已经有回补流水 → 订单已经取消并回补过了（回补消息先到），<b>不再扣</b>，否则这几件库存就永远少了（防悬挂）；</li>
     *     <li>已经有扣减流水 → 这条消息处理过了（重复投递），按流水算出有没有缺货，原样返回；</li>
     *     <li>逐个扣：够的扣掉并写 -quantity 的流水；不够的写 change_num = 0 的流水，表示"这件缺货，MySQL 没扣"。</li>
     * </ol>
     * 不够的那件不回滚整个订单：够的几件照常扣，订单取消后按流水回补（7.5 只回补真正扣过的）。
     */
    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public boolean deductInDb(StockDeductMsg msg) {
        Long orderId = msg.getOrderId();
        List<StockRestoreMsg.Item> items = sortedItems(msg.getItems());

        // 1. 加锁
        goodsMapper.selectForUpdate(items.stream().map(StockRestoreMsg.Item::getGoodsId).toList());

        // 2、3. 查这个订单已有的流水
        List<StockLog> logs = listLogs(orderId);
        if (logs.stream().anyMatch(l -> isType(l, StockChangeType.RESTORE))) {
            log.info("订单已回补，跳过落库扣减（防悬挂）orderId={}", orderId);
            return false;
        }
        List<StockLog> deducted = logs.stream().filter(l -> isType(l, StockChangeType.DEDUCT)).toList();
        if (!deducted.isEmpty()) {
            log.info("落库扣减已处理过 orderId={}", orderId);
            return deducted.stream().anyMatch(l -> l.getChangeNum() == 0);
        }

        // 4. 逐个扣
        boolean shortage = false;
        for (StockRestoreMsg.Item item : items) {
            int rows = goodsMapper.deductStock(item.getGoodsId(), item.getQuantity());
            if (rows == 1) {
                stockLogMapper.insert(newLog(orderId, item.getGoodsId(), StockChangeType.DEDUCT, -item.getQuantity()));
            } else {
                // Redis 预扣成功了，MySQL 却不够：正常不会发生（MySQL 只会比 Redis 多），说明 Redis 数据丢过
                shortage = true;
                stockLogMapper.insert(newLog(orderId, item.getGoodsId(), StockChangeType.DEDUCT, 0));
                log.error("落库扣减时 MySQL 库存不足，订单将按缺货取消 orderId={} goodsId={} quantity={}",
                        orderId, item.getGoodsId(), item.getQuantity());
            }
        }
        return shortage;
    }

    // ======================== 7.5 回补 ========================

    /**
     * 每个商品按它的扣减流水分三种情况：
     * <table border="1">
     *     <tr><th>扣减流水</th><th>MySQL</th><th>Redis</th><th>说明</th></tr>
     *     <tr><td>-quantity</td><td>加回去</td><td>加回去</td><td>正常情况</td></tr>
     *     <tr><td>没有</td><td>不动</td><td>加回去</td><td>空回滚：回补消息比扣减消息先到，MySQL 还没扣，但 Redis 下单时已经扣了；
     *         扣减消息之后再到时，看到回补流水就跳过</td></tr>
     *     <tr><td>0（缺货）</td><td>不动</td><td>不动</td><td>MySQL 没扣过；Redis 也不加：Redis 比 MySQL 多出来的那部分本来就不存在，
     *         这次扣掉正好把差额消掉</td></tr>
     * </table>
     * 不管哪种都写一条回补流水（不动的写 0），作为"这个订单回补过了"的标记。
     */
    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public RedisRestore restoreInDb(StockRestoreMsg msg) {
        Long orderId = msg.getOrderId();
        List<StockRestoreMsg.Item> items = sortedItems(msg.getItems());

        // 1. 加锁，顺便拿到 merchantId（一个订单的商品都属于同一个商户）
        List<Goods> goods = goodsMapper.selectForUpdate(items.stream().map(StockRestoreMsg.Item::getGoodsId).toList());
        Long merchantId = goods.isEmpty() ? null : goods.get(0).getMerchantId();

        // 2. 按流水判断
        List<StockLog> logs = listLogs(orderId);
        Map<Long, Integer> deducted = new HashMap<>();
        boolean restored = false;
        for (StockLog l : logs) {
            if (isType(l, StockChangeType.DEDUCT)) {
                deducted.put(l.getGoodsId(), l.getChangeNum());
            } else if (isType(l, StockChangeType.RESTORE)) {
                restored = true;
            }
        }

        List<StockRestoreMsg.Item> redisItems = new ArrayList<>(items.size());
        for (StockRestoreMsg.Item item : items) {
            Integer changeNum = deducted.get(item.getGoodsId());
            boolean shortage = changeNum != null && changeNum == 0;
            if (!shortage) {
                redisItems.add(item);
            }
            // 重复投递：MySQL 已经回补过，只需要把 Redis 要加的商品算出来（Redis 那边自己有回补标记，不会多加）
            if (restored) {
                continue;
            }
            boolean deductedInDb = changeNum != null && changeNum < 0;
            if (deductedInDb) {
                // 商品已删除时影响 0 行，忽略
                goodsMapper.restoreStock(item.getGoodsId(), item.getQuantity());
            }
            stockLogMapper.insert(newLog(orderId, item.getGoodsId(), StockChangeType.RESTORE,
                    deductedInDb ? item.getQuantity() : 0));
        }
        if (restored) {
            log.info("MySQL 已回补过，只检查 Redis orderId={}", orderId);
        }
        return new RedisRestore(merchantId, redisItems);
    }

    // ======================== 2.9 / 2.10 商户改库存 ========================

    /**
     * 商户填的是"现在能卖多少"（比如盘点后货架上还有 20 件）。
     * <pre>
     * 1. 锁住商品行：同一个商品的改库存、落库扣减、回补排队，防止两个商户请求同时改算错差值
     * 2. Redis 里还没有就先加载
     * 3. Lua 原子地"读旧值 + 写新值"，得到差值 delta = 新值 - 旧值
     * 4. MySQL：stock = stock + delta，再写一条调整流水
     * </pre>
     * <b>为什么 MySQL 按差值改，不直接覆盖成新值</b>：MySQL 比 Redis 慢半拍，假设 Redis = 10，还有 2 件的扣减消息没落库，
     * MySQL = 12。商户改成 20：直接覆盖 MySQL = 20，等那 2 件落库后变成 18，和 Redis 的 20 对不上；
     * 按差值 +10，MySQL = 22，落库后 = 20，两边一致。
     * <p>
     * 第 3 步改了 Redis 但数据库后面失败回滚时，事务回调里把 Redis 按差值改回去。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void adjust(Goods goods, int newStock) {
        Long merchantId = goods.getMerchantId();
        Long goodsId = goods.getId();

        // 1. 加锁，并拿到加锁后的最新库存（加载 Redis 要用）
        List<Goods> locked = goodsMapper.selectForUpdate(List.of(goodsId));
        if (locked.isEmpty()) {
            throw new BizException(MerchantErrorCode.GOODS_NOT_FOUND);
        }

        // 2、3. 改 Redis，拿到旧值
        stockRedis.loadIfAbsent(merchantId, locked);
        long old = stockRedis.set(merchantId, goodsId, newStock);
        if (old < 0) {
            // 刚加载完就没了，只可能是 Redis 被清空了，让商户重试
            throw new BizException(CommonErrorCode.SYSTEM_ERROR, "库存加载失败，请重试");
        }
        int delta = newStock - (int) old;
        if (delta == 0) {
            return;
        }
        compensateRedisOnRollback(merchantId, goodsId, delta);

        // 4. MySQL 按差值改 + 流水
        goodsMapper.addStock(goodsId, delta);
        stockLogMapper.insert(newLog(IdWorker.getId(), goodsId, StockChangeType.ADJUST, delta));
        log.info("商户修改库存 goodsId={} {} → {}（差值 {}）", goodsId, old, newStock, delta);
    }

    /** 事务回滚后把 Redis 改回去。回滚原因可能在 adjust 之后（同一个事务里改名称、价格失败），所以挂在事务回调上 */
    private void compensateRedisOnRollback(Long merchantId, Long goodsId, int delta) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_ROLLED_BACK) {
                    return;
                }
                try {
                    stockRedis.incr(merchantId, goodsId, -delta);
                    log.warn("修改库存的事务回滚，Redis 已改回 goodsId={} delta={}", goodsId, -delta);
                } catch (Exception e) {
                    log.error("修改库存的事务回滚，Redis 改回失败，需要人工核对 goodsId={} delta={}", goodsId, -delta, e);
                }
            }
        });
    }

    // ======================== 私有方法 ========================

    /** 按 goodsId 升序：和加锁顺序一致 */
    private List<StockRestoreMsg.Item> sortedItems(List<StockRestoreMsg.Item> items) {
        List<StockRestoreMsg.Item> sorted = new ArrayList<>(items);
        sorted.sort(Comparator.comparing(StockRestoreMsg.Item::getGoodsId));
        return sorted;
    }

    private List<StockLog> listLogs(Long orderId) {
        return stockLogMapper.selectList(Wrappers.<StockLog>lambdaQuery().eq(StockLog::getOrderId, orderId));
    }

    private boolean isType(StockLog stockLog, StockChangeType type) {
        return type.getCode().equals(stockLog.getType());
    }

    private StockLog newLog(Long orderId, Long goodsId, StockChangeType type, int changeNum) {
        StockLog stockLog = new StockLog();
        stockLog.setOrderId(orderId);
        stockLog.setGoodsId(goodsId);
        stockLog.setType(type.getCode());
        stockLog.setChangeNum(changeNum);
        return stockLog;
    }
}
