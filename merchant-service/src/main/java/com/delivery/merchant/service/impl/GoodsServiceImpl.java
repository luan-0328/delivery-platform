package com.delivery.merchant.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.delivery.api.merchant.enums.MerchantErrorCode;
import com.delivery.common.core.exception.BizException;
import com.delivery.common.core.result.PageResult;
import com.delivery.merchant.dto.GoodsQueryReq;
import com.delivery.merchant.dto.GoodsReq;
import com.delivery.merchant.dto.GoodsUpdateReq;
import com.delivery.merchant.entity.Goods;
import com.delivery.merchant.mapper.GoodsMapper;
import com.delivery.merchant.service.GoodsService;
import com.delivery.merchant.service.MerchantService;
import com.delivery.merchant.service.StockService;
import com.delivery.merchant.support.StockRedisSupport;
import com.delivery.merchant.vo.GoodsVO;
import com.delivery.common.redis.constant.RedisKeys;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.BeanUtils;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class GoodsServiceImpl extends ServiceImpl<GoodsMapper, Goods> implements GoodsService {

    /** 商品状态 */
    private static final int STATUS_OFF = 0;
    private static final int STATUS_ON = 1;

    /** 没抢到重建锁时的重试次数、间隔，以及锁租期（和商户详情一致） */
    private static final int REBUILD_RETRY_TIMES = 3;
    private static final long REBUILD_RETRY_INTERVAL_MS = 50;
    private static final long REBUILD_LOCK_LEASE_SECONDS = 10;

    private final MerchantService merchantService;
    private final StockService stockService;
    private final StockRedisSupport stockRedis;
    private final RedisTemplate<String, Object> redisTemplate;
    private final RedissonClient redissonClient;

    // ======================== 2.7 用户浏览 ========================

    /**
     * Cache Aside，和商户详情（MerchantServiceImpl#getMerchantCached）同一套思路：
     * <ul>
     *     <li>穿透：第 1 步先确认商户存在，乱传的 merchantId 被商户的空值缓存挡住；
     *         商户存在但没有商品时缓存空列表，空列表本身就是"空值"，不需要另外的 null key；</li>
     *     <li>击穿：Redisson 互斥重建，只让一个线程查库；</li>
     *     <li>雪崩：TTL 加随机值。</li>
     * </ul>
     * 不需要判断"热门"：查询时才建缓存 + TTL 过期，常被访问的商户一直在缓存里，冷门的过期后就不在了。
     * <p>
     * 缓存里的库存是建缓存那一刻 MySQL 的值，返回前用 Redis 的实时库存覆盖（一次 HMGET），用户看到的库存不会滞后。
     */
    @Override
    public List<GoodsVO> listOnShelf(Long merchantId) {
        // 1. 商户不存在 → 20001。打烊的商户也能看商品（能看不能下单）
        merchantService.getMerchantCached(merchantId);
        return overlayStock(merchantId, listOnShelfCached(merchantId));
    }

    private List<GoodsVO> listOnShelfCached(Long merchantId) {

        String key = RedisKeys.merchantGoods(merchantId);
        for (int i = 0; i <= REBUILD_RETRY_TIMES; i++) {
            // 2. 查缓存，命中直接返回（空列表也算命中）
            List<GoodsVO> cached = readCache(key);
            if (cached != null) {
                return cached;
            }
            // 3. 没命中：抢锁重建，抢不到等 50ms 再读缓存
            RLock lock = redissonClient.getLock(RedisKeys.merchantGoodsRebuildLock(merchantId));
            boolean locked = false;
            try {
                locked = lock.tryLock(0, REBUILD_LOCK_LEASE_SECONDS, TimeUnit.SECONDS);
                if (locked) {
                    return rebuildCache(merchantId, key);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } finally {
                if (locked && lock.isHeldByCurrentThread()) {
                    lock.unlock();
                }
            }
            if (!sleepQuietly(REBUILD_RETRY_INTERVAL_MS)) {
                break;
            }
        }
        // 4. 重试几次还没等到缓存，直接查库返回，不写缓存
        return queryOnShelf(merchantId);
    }

    /** 拿到锁之后执行：双重检查 → 查库 → 写缓存 */
    private List<GoodsVO> rebuildCache(Long merchantId, String key) {
        List<GoodsVO> cached = readCache(key);
        if (cached != null) {
            return cached;
        }
        List<GoodsVO> list = queryOnShelf(merchantId);
        Duration ttl = Duration.ofMinutes(RedisKeys.MERCHANT_GOODS_TTL_MINUTES)
                .plusSeconds(ThreadLocalRandom.current().nextLong(RedisKeys.MERCHANT_GOODS_TTL_RANDOM_SECONDS + 1));
        redisTemplate.opsForValue().set(key, list, ttl);
        return list;
    }

    /**
     * 只返回上架的，按创建时间倒序。
     * 返回 ArrayList：stream().toList() / List.of() 是 JDK 内部的不可变集合，
     * 存进 Redis 不报错，但读出来时 Jackson 还原不了，会抛 SerializationException（实测过）。
     */
    private List<GoodsVO> queryOnShelf(Long merchantId) {
        List<Goods> goods = lambdaQuery()
                .eq(Goods::getMerchantId, merchantId)
                .eq(Goods::getStatus, STATUS_ON)
                .orderByDesc(Goods::getCreateTime)
                .list();
        List<GoodsVO> list = new ArrayList<>(goods.size());
        for (Goods g : goods) {
            list.add(toVO(g));
        }
        return list;
    }

    @SuppressWarnings("unchecked")
    private List<GoodsVO> readCache(String key) {
        Object value = redisTemplate.opsForValue().get(key);
        return value instanceof List<?> list ? (List<GoodsVO>) list : null;
    }

    /**
     * 商户改了商品（2.8 ~ 2.11）就删缓存，下次查询重建。
     * 在事务里调用时（2.9、2.10），要等事务提交之后再删：提交前删掉，别的请求可能读到旧数据又写回缓存。
     * <p>
     * 下单扣库存、回补库存不调用它：库存每单都变，删了热门商户的缓存就存不住。
     * 缓存里的库存不准没关系，返回前会用 Redis 的实时库存覆盖（{@link #overlayStock}），下单也以 Redis 为准。
     */
    private void evictCache(Long merchantId) {
        String key = RedisKeys.merchantGoods(merchantId);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    redisTemplate.delete(key);
                }
            });
        } else {
            redisTemplate.delete(key);
        }
    }

    private boolean sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    // ======================== 2.8 ~ 2.12 商户管理自己的商品 ========================

    @Override
    public Long addGoods(Long userId, GoodsReq req) {
        // getByUserIdOrThrow 查不到会直接抛 20001，后面不需要再判断 merchantId == null
        Long merchantId = merchantService.getByUserIdOrThrow(userId).getId();

        Goods goods = new Goods();
        BeanUtils.copyProperties(req, goods);
        // 归属来自登录态，放在 copyProperties 之后 set，保证不会被请求体覆盖
        goods.setMerchantId(merchantId);
        if (goods.getStatus() == null) {
            goods.setStatus(STATUS_ON);
        }
        // save 之后 MyBatis-Plus 才会把生成的雪花 id 回填到 goods.id
        save(goods);
        evictCache(merchantId);

        // 初始库存写进 Redis。失败也不影响：第一次下单校验商品（6.2.3）时会从 MySQL 加载
        try {
            stockRedis.put(merchantId, goods.getId(), goods.getStock());
        } catch (Exception e) {
            log.warn("新增商品写 Redis 库存失败，等下单时再加载 goodsId={}", goods.getId(), e);
        }
        return goods.getId();
    }

    /**
     * 名称、价格、库存在一个事务里改：库存改失败，名称和价格也不改。
     * 库存怎么改见 {@link StockService#adjust}（Redis 改成新值，MySQL 按差值加减）。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateGoods(Long userId, Long goodsId, GoodsUpdateReq req) {
        Goods goods = getOwnedGoods(userId, goodsId);

        // 只放 id 和传了的字段：updateById 会跳过 null 字段，没传的列保持原值
        Goods update = new Goods();
        update.setId(goods.getId());
        boolean changed = false;
        if (StringUtils.hasText(req.getName())) {
            update.setName(req.getName().trim());
            changed = true;
        }
        if (req.getPrice() != null) {
            update.setPrice(req.getPrice());
            changed = true;
        }
        if (changed) {
            updateById(update);
        }
        if (req.getStock() != null) {
            stockService.adjust(goods, req.getStock());
            changed = true;
        }
        if (changed) {
            // 在事务里：evictCache 会等提交之后再删
            evictCache(goods.getMerchantId());
        }
    }

    /**
     * 只改库存，和 2.9 带 stock 的效果一样。不能直接 update stock = ?，原因见 {@link StockService#adjust}
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStock(Long userId, Long goodsId, Integer stock) {
        Goods goods = getOwnedGoods(userId, goodsId);
        stockService.adjust(goods, stock);
        // 在事务里：evictCache 会等提交之后再删
        evictCache(goods.getMerchantId());
    }

    @Override
    public void updateStatus(Long userId, Long goodsId, Integer status) {
        Goods goods = getOwnedGoods(userId, goodsId);

        Goods update = new Goods();
        update.setId(goods.getId());
        update.setStatus(status);
        updateById(update);
        evictCache(goods.getMerchantId());
    }

    @Override
    public PageResult<GoodsVO> listMine(Long userId, GoodsQueryReq req) {
        Long merchantId = merchantService.getByUserIdOrThrow(userId).getId();

        Page<Goods> page = lambdaQuery()
                .eq(Goods::getMerchantId, merchantId)
                // 第一个参数是条件：status 不传时不拼这个条件（否则会变成 status = null，一条都查不到）
                .eq(req.getStatus() != null, Goods::getStatus, req.getStatus())
                .orderByDesc(Goods::getCreateTime)
                .page(new Page<>(req.getPageNum(), req.getPageSize()));

        List<GoodsVO> list = new ArrayList<>(page.getRecords().size());
        for (Goods goods : page.getRecords()) {
            list.add(toVO(goods));
        }
        // 商户看到的也是 Redis 的实时可售库存（MySQL 可能还有几笔扣减没落库）
        return PageResult.of(page.getTotal(), overlayStock(merchantId, list));
    }

    // ======================== 私有方法 ========================

    /**
     * 当前商户的商品：不存在（含已逻辑删除）→ 20003，不是自己的 → 20007。
     * 先查出来再判断，才能区分这两种错误；把 merchant_id 直接写进 UPDATE 的 WHERE 里只能得到"更新了 0 行"。
     */
    private Goods getOwnedGoods(Long userId, Long goodsId) {
        Long merchantId = merchantService.getByUserIdOrThrow(userId).getId();
        Goods goods = getById(goodsId);
        if (goods == null) {
            throw new BizException(MerchantErrorCode.GOODS_NOT_FOUND);
        }
        if (!merchantId.equals(goods.getMerchantId())) {
            throw new BizException(MerchantErrorCode.GOODS_NOT_BELONG);
        }
        return goods;
    }

    /**
     * 用 Redis 的实时库存覆盖列表上的库存。Redis 里没有的（还没加载）保持 MySQL 的值。
     * 传进来的 list 是新反序列化 / 新建的对象，直接改不会影响缓存里的数据
     */
    private List<GoodsVO> overlayStock(Long merchantId, List<GoodsVO> list) {
        if (list.isEmpty()) {
            return list;
        }
        Map<Long, Integer> stocks = stockRedis.get(merchantId, list.stream().map(GoodsVO::getId).toList());
        for (GoodsVO vo : list) {
            Integer stock = stocks.get(vo.getId());
            if (stock != null) {
                vo.setStock(stock);
            }
        }
        return list;
    }

    /** GoodsVO 和 Goods 的同名字段类型都一致，BeanUtils 可以全部拷过去 */
    private GoodsVO toVO(Goods goods) {
        GoodsVO vo = new GoodsVO();
        BeanUtils.copyProperties(goods, vo);
        return vo;
    }
}
