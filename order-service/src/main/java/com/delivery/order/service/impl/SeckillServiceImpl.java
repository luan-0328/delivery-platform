package com.delivery.order.service.impl;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.delivery.api.merchant.client.MerchantClient;
import com.delivery.api.merchant.dto.MerchantBriefDTO;
import com.delivery.api.merchant.enums.MerchantErrorCode;
import com.delivery.api.order.enums.OrderErrorCode;
import com.delivery.api.user.client.UserClient;
import com.delivery.api.user.dto.AddressDTO;
import com.delivery.api.user.enums.UserErrorCode;
import com.delivery.common.core.enums.OrderStatus;
import com.delivery.common.core.enums.PayStatus;
import com.delivery.common.core.enums.UserRole;
import com.delivery.common.core.exception.BizException;
import com.delivery.common.core.model.PageReq;
import com.delivery.common.core.result.PageResult;
import com.delivery.common.mq.constant.MqConstants;
import com.delivery.common.mq.message.MqMessage;
import com.delivery.common.mq.message.SeckillOrderMsg;
import com.delivery.order.config.OrderProperties;
import com.delivery.order.dto.SeckillGoodsReq;
import com.delivery.order.entity.Order;
import com.delivery.order.entity.OrderItem;
import com.delivery.order.entity.OrderStatusLog;
import com.delivery.order.entity.SeckillGoods;
import com.delivery.order.entity.SeckillOrder;
import com.delivery.order.mapper.OrderItemMapper;
import com.delivery.order.mapper.OrderMapper;
import com.delivery.order.mapper.OrderStatusLogMapper;
import com.delivery.order.mapper.SeckillGoodsMapper;
import com.delivery.order.mapper.SeckillOrderMapper;
import com.delivery.order.service.SeckillService;
import com.delivery.order.support.OrderEventPublisher;
import com.delivery.order.support.OrderNoGenerator;
import com.delivery.order.support.SeckillRedisSupport;
import com.delivery.order.support.SeckillRedisSupport.PendingRecord;
import com.delivery.order.vo.SeckillGoodsVO;
import com.delivery.order.vo.SeckillListVO;
import com.delivery.order.vo.SeckillReconcileVO;
import com.delivery.order.vo.SeckillResultVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * 秒杀（接口文档 3.15）
 * <pre>
 * 抢购接口：Lua（判时间 + 判重 + 扣 Redis 库存 + 写待发消息）→ 发 MQ → 返回"排队中"。全程不查库
 * 消费者：  校验地址和商户 → 一个本地事务（扣 MySQL + t_seckill_order + 订单）→ 删待发消息 → ACK
 * 定时任务：待发消息超时还在就补发；消费端靠 uk_goods_user 幂等
 * </pre>
 * 不用分布式事务：秒杀商品和订单在同一个库，一个本地事务就够了；AT 的全局锁也会让热点行串行，扛不住秒杀。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SeckillServiceImpl implements SeckillService {

    private static final int ORDER_TYPE_SECKILL = 1;
    private static final int LIST_LIMIT = 50;

    /** 秒杀页的商品基础信息缓存时间：页面会反复刷新，活动信息几乎不变，没必要每次查库 */
    private static final long LIST_CACHE_MILLIS = 2000;

    private final SeckillGoodsMapper seckillGoodsMapper;
    private final SeckillOrderMapper seckillOrderMapper;
    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final OrderStatusLogMapper orderStatusLogMapper;
    private final MerchantClient merchantClient;
    private final UserClient userClient;
    private final SeckillRedisSupport seckillRedis;
    private final OrderEventPublisher orderEventPublisher;
    private final OrderProperties orderProperties;
    private final RabbitTemplate rabbitTemplate;
    private final TransactionTemplate transactionTemplate;

    private volatile List<SeckillGoods> cachedList;
    private volatile long cachedAt;

    // ======================== 商户 ========================

    @Override
    public Long create(Long userId, SeckillGoodsReq req) {
        checkReq(req);
        MerchantBriefDTO merchant = merchantClient.getByUserId(userId).unwrap();

        SeckillGoods goods = new SeckillGoods();
        goods.setMerchantId(merchant.getMerchantId());
        goods.setMerchantName(merchant.getName());
        copyReq(req, goods);
        seckillGoodsMapper.insert(goods);

        // 预热失败不影响创建，定时任务会补
        preheatQuietly(goods);
        cachedList = null;
        return goods.getId();
    }

    @Override
    public void update(Long userId, Long id, SeckillGoodsReq req) {
        checkReq(req);
        SeckillGoods goods = getMineNotStarted(userId, id);
        copyReq(req, goods);
        seckillGoodsMapper.updateById(goods);
        preheatQuietly(goods);
        cachedList = null;
    }

    @Override
    public void delete(Long userId, Long id) {
        getMineNotStarted(userId, id);
        seckillGoodsMapper.deleteById(id);
        seckillRedis.removeGoods(id);
        cachedList = null;
    }

    @Override
    public PageResult<SeckillGoodsVO> listMine(Long userId, PageReq req) {
        Long merchantId = merchantClient.getByUserId(userId).unwrap().getMerchantId();
        Page<SeckillGoods> page = seckillGoodsMapper.selectPage(new Page<>(req.getPageNum(), req.getPageSize()),
                Wrappers.<SeckillGoods>lambdaQuery()
                        .eq(SeckillGoods::getMerchantId, merchantId)
                        .orderByDesc(SeckillGoods::getCreateTime));
        return PageResult.of(page.getTotal(), page.getRecords().stream().map(g -> toVO(g, false)).toList());
    }

    @Override
    public SeckillReconcileVO reconcile(Long userId, Long id) {
        SeckillGoods goods = getMine(userId, id);
        int pending = (int) seckillRedis.listPending().stream()
                .filter(r -> id.equals(r.msg().getSeckillGoodsId()))
                .count();
        Integer redisStock = seckillRedis.remainStock(id);
        int activeOrders = seckillOrderMapper.countActive(id);

        SeckillReconcileVO vo = new SeckillReconcileVO();
        vo.setTotalStock(goods.getTotalStock());
        vo.setMysqlStock(goods.getStock());
        vo.setRedisStock(redisStock);
        vo.setActiveOrders(activeOrders);
        vo.setPending(pending);
        vo.setConsistent(goods.getTotalStock() - goods.getStock() == activeOrders
                && (redisStock == null || goods.getStock() - pending == redisStock));
        return vo;
    }

    private void checkReq(SeckillGoodsReq req) {
        if (req.getSeckillPrice().compareTo(req.getOriginalPrice()) > 0) {
            throw new BizException(OrderErrorCode.SECKILL_PRICE_INVALID);
        }
        if (!req.getStartTime().isAfter(LocalDateTime.now()) || !req.getEndTime().isAfter(req.getStartTime())) {
            throw new BizException(OrderErrorCode.SECKILL_TIME_INVALID);
        }
    }

    private void copyReq(SeckillGoodsReq req, SeckillGoods goods) {
        goods.setName(req.getName());
        goods.setOriginalPrice(req.getOriginalPrice());
        goods.setSeckillPrice(req.getSeckillPrice());
        goods.setTotalStock(req.getTotalStock());
        goods.setStock(req.getTotalStock());
        goods.setStartTime(req.getStartTime());
        goods.setEndTime(req.getEndTime());
    }

    private SeckillGoods getMine(Long userId, Long id) {
        Long merchantId = merchantClient.getByUserId(userId).unwrap().getMerchantId();
        SeckillGoods goods = seckillGoodsMapper.selectById(id);
        if (goods == null) {
            throw new BizException(OrderErrorCode.SECKILL_NOT_FOUND);
        }
        if (!merchantId.equals(goods.getMerchantId())) {
            throw new BizException(OrderErrorCode.ORDER_NO_PERMISSION);
        }
        return goods;
    }

    /** 活动开始后不能改：Redis 里的库存已经在被扣了，改了两边就对不上 */
    private SeckillGoods getMineNotStarted(Long userId, Long id) {
        SeckillGoods goods = getMine(userId, id);
        if (!goods.getStartTime().isAfter(LocalDateTime.now())) {
            throw new BizException(OrderErrorCode.SECKILL_LOCKED);
        }
        return goods;
    }

    private void preheatQuietly(SeckillGoods goods) {
        try {
            seckillRedis.preheat(goods);
        } catch (Exception e) {
            log.warn("秒杀商品预热失败，等定时任务补 id={} reason={}", goods.getId(), e.toString());
        }
    }

    // ======================== 顾客 ========================

    @Override
    public SeckillListVO list(Long userId) {
        List<SeckillGoodsVO> list = cachedGoods().stream().map(g -> toVO(g, seckillRedis.hasBought(g.getId(), userId))).toList();
        return new SeckillListVO(LocalDateTime.now(), list);
    }

    /** 没结束的活动。本地缓存 2 秒，每个实例各缓存一份，多实例之间短暂不一致没关系 */
    private List<SeckillGoods> cachedGoods() {
        List<SeckillGoods> cached = cachedList;
        if (cached != null && System.currentTimeMillis() - cachedAt < LIST_CACHE_MILLIS) {
            return cached;
        }
        List<SeckillGoods> fresh = seckillGoodsMapper.selectList(Wrappers.<SeckillGoods>lambdaQuery()
                .gt(SeckillGoods::getEndTime, LocalDateTime.now())
                .orderByAsc(SeckillGoods::getStartTime)
                .last("LIMIT " + LIST_LIMIT));
        cachedList = fresh;
        cachedAt = System.currentTimeMillis();
        return fresh;
    }

    private SeckillGoodsVO toVO(SeckillGoods goods, boolean bought) {
        SeckillGoodsVO vo = new SeckillGoodsVO();
        vo.setId(goods.getId());
        vo.setMerchantId(goods.getMerchantId());
        vo.setMerchantName(goods.getMerchantName());
        vo.setName(goods.getName());
        vo.setOriginalPrice(goods.getOriginalPrice());
        vo.setSeckillPrice(goods.getSeckillPrice());
        vo.setTotalStock(goods.getTotalStock());
        // 活动期间读 Redis 才是实时的；key 过期后退回 MySQL
        Integer redisStock = seckillRedis.remainStock(goods.getId());
        vo.setRemainStock(redisStock != null ? redisStock : goods.getStock());
        vo.setStartTime(goods.getStartTime());
        vo.setEndTime(goods.getEndTime());
        vo.setBought(bought);
        return vo;
    }

    @Override
    public SeckillResultVO buy(Long userId, Long id, Long addressId) {
        // 先生成订单 id：它是待发消息的 key，补发时不变
        SeckillOrderMsg msg = new SeckillOrderMsg(IdWorker.getId(), id, userId, addressId);
        long code = seckillRedis.tryBuy(msg);
        if (code != SeckillRedisSupport.BUY_OK) {
            throw new BizException(buyError(code));
        }
        publish(msg);
        return new SeckillResultVO(SeckillResultVO.QUEUING, msg.getOrderId(), null);
    }

    private OrderErrorCode buyError(long code) {
        if (code == SeckillRedisSupport.BUY_SOLD_OUT) {
            return OrderErrorCode.SECKILL_SOLD_OUT;
        }
        if (code == SeckillRedisSupport.BUY_REPEAT) {
            return OrderErrorCode.SECKILL_REPEAT;
        }
        if (code == SeckillRedisSupport.BUY_NOT_STARTED) {
            return OrderErrorCode.SECKILL_NOT_STARTED;
        }
        if (code == SeckillRedisSupport.BUY_ENDED) {
            return OrderErrorCode.SECKILL_ENDED;
        }
        return OrderErrorCode.SECKILL_NOT_FOUND;
    }

    /** 不抛异常：发失败了待发消息还在 Redis 里，定时任务会补发，用户看到的还是"排队中" */
    @Override
    public void publish(SeckillOrderMsg msg) {
        try {
            rabbitTemplate.convertAndSend(MqConstants.SECKILL_EXCHANGE, MqConstants.SECKILL_ORDER_KEY,
                    MqMessage.of(msg.getOrderId(), msg));
        } catch (Exception e) {
            log.warn("秒杀消息发送失败，等定时任务补发 orderId={} reason={}", msg.getOrderId(), e.toString());
        }
    }

    @Override
    public SeckillResultVO result(Long userId, Long id) {
        SeckillOrder order = findRecord(id, userId);
        if (order != null) {
            return new SeckillResultVO(SeckillResultVO.SUCCESS, order.getOrderId(), null);
        }
        String reason = seckillRedis.failReason(id, userId);
        if (reason != null) {
            return new SeckillResultVO(SeckillResultVO.FAILED, null, reason);
        }
        String status = seckillRedis.hasBought(id, userId) ? SeckillResultVO.QUEUING : SeckillResultVO.NONE;
        return new SeckillResultVO(status, null, null);
    }

    private SeckillOrder findRecord(Long goodsId, Long userId) {
        return seckillOrderMapper.selectOne(Wrappers.<SeckillOrder>lambdaQuery()
                .eq(SeckillOrder::getSeckillGoodsId, goodsId)
                .eq(SeckillOrder::getUserId, userId));
    }

    // ======================== 消费者 ========================

    /** MySQL 没库存时用它跳出事务，让事务回滚 */
    private static class MysqlSoldOutException extends RuntimeException {
    }

    @Override
    public void createOrder(SeckillOrderMsg msg) {
        // 处理过了（重复投递、定时任务补发）。唯一索引是最终防线，这里只是省掉后面的 Feign 调用
        if (findRecord(msg.getSeckillGoodsId(), msg.getUserId()) != null) {
            seckillRedis.removePending(msg.getOrderId());
            return;
        }

        SeckillGoods goods = seckillGoodsMapper.selectById(msg.getSeckillGoodsId());
        if (goods == null) {
            seckillRedis.release(msg, OrderErrorCode.SECKILL_NOT_FOUND.getMessage());
            return;
        }

        // 项目规则：远程调用放在事务外面，事务里只有数据库操作
        AddressDTO address;
        MerchantBriefDTO merchant;
        try {
            address = userClient.getAddress(msg.getAddressId(), msg.getUserId()).unwrap();
            merchant = merchantClient.check(goods.getMerchantId()).unwrap();
        } catch (BizException e) {
            if (isPermanent(e)) {
                seckillRedis.release(msg, e.getMessage());
                return;
            }
            // 503 这类临时问题：抛出去，消息重试
            throw e;
        }

        try {
            transactionTemplate.executeWithoutResult(status -> insertOrder(msg, goods, address, merchant));
        } catch (DuplicateKeyException e) {
            log.info("秒杀消息重复，唯一索引拦截 orderId={} userId={}", msg.getOrderId(), msg.getUserId());
        } catch (MysqlSoldOutException e) {
            log.error("秒杀 MySQL 库存已空但 Redis 放行，需要对账 goodsId={} orderId={}", msg.getSeckillGoodsId(), msg.getOrderId());
            seckillRedis.failWithoutRelease(msg, OrderErrorCode.SECKILL_SOLD_OUT.getMessage());
            return;
        }
        seckillRedis.removePending(msg.getOrderId());
    }

    /** 这些错误重试多少次都一样，直接判失败、还名额 */
    private boolean isPermanent(BizException e) {
        return Objects.equals(e.getCode(), UserErrorCode.ADDRESS_NOT_FOUND.getCode())
                || Objects.equals(e.getCode(), MerchantErrorCode.MERCHANT_NOT_FOUND.getCode())
                || Objects.equals(e.getCode(), MerchantErrorCode.MERCHANT_CLOSED.getCode());
    }

    private void insertOrder(SeckillOrderMsg msg, SeckillGoods goods, AddressDTO address, MerchantBriefDTO merchant) {
        if (seckillGoodsMapper.deductStock(goods.getId()) == 0) {
            throw new MysqlSoldOutException();
        }

        // 先插抢购记录：重复消息在这里撞唯一索引，整个事务回滚，刚扣的库存也回去了
        SeckillOrder record = new SeckillOrder();
        record.setSeckillGoodsId(goods.getId());
        record.setUserId(msg.getUserId());
        record.setOrderId(msg.getOrderId());
        seckillOrderMapper.insert(record);

        BigDecimal goodsAmount = goods.getSeckillPrice().setScale(2, RoundingMode.HALF_UP);
        BigDecimal deliveryFee = orderProperties.getDeliveryFee().setScale(2, RoundingMode.HALF_UP);

        Order order = new Order();
        order.setId(msg.getOrderId());
        order.setOrderNo(OrderNoGenerator.orderNo(msg.getOrderId()));
        order.setUserId(msg.getUserId());
        order.setOrderType(ORDER_TYPE_SECKILL);
        order.setMerchantId(merchant.getMerchantId());
        order.setMerchantName(merchant.getName());
        order.setMerchantAddress(merchant.getAddress());
        order.setMerchantLng(merchant.getLng());
        order.setMerchantLat(merchant.getLat());
        order.setStatus(OrderStatus.WAIT_PAY.getCode());
        order.setPayStatus(PayStatus.UNPAID.getCode());
        order.setGoodsAmount(goodsAmount);
        order.setDeliveryFee(deliveryFee);
        order.setTotalAmount(goodsAmount.add(deliveryFee));
        order.setReceiverName(address.getContact());
        order.setReceiverPhone(address.getPhone());
        order.setReceiverAddress(address.getAddress());
        order.setReceiverLng(address.getLng());
        order.setReceiverLat(address.getLat());
        orderMapper.insert(order);

        OrderItem item = new OrderItem();
        item.setOrderId(order.getId());
        item.setGoodsId(goods.getId());
        item.setGoodsName(goods.getName());
        item.setPrice(goods.getSeckillPrice());
        item.setQuantity(1);
        orderItemMapper.insert(item);

        OrderStatusLog statusLog = new OrderStatusLog();
        statusLog.setOrderId(order.getId());
        statusLog.setFromStatus(null);
        statusLog.setToStatus(OrderStatus.WAIT_PAY.getCode());
        statusLog.setOperatorId(msg.getUserId());
        statusLog.setOperatorRole(UserRole.USER.name());
        statusLog.setRemark("秒杀下单");
        orderStatusLogMapper.insert(statusLog);

        // 后面的支付超时、取消、接单、派单和普通订单完全一样
        orderEventPublisher.payTimeoutInLocalTx(order.getId());
    }

    // ======================== 回补 ========================

    @Override
    public boolean restoreIfSeckill(Order order) {
        if (!Objects.equals(order.getOrderType(), ORDER_TYPE_SECKILL)) {
            return false;
        }
        SeckillOrder record = seckillOrderMapper.selectOne(Wrappers.<SeckillOrder>lambdaQuery()
                .eq(SeckillOrder::getOrderId, order.getId()));
        seckillGoodsMapper.restoreStock(record.getSeckillGoodsId());

        // 提交后才加 Redis：事务回滚时不能把名额放出去
        Long goodsId = record.getSeckillGoodsId();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    seckillRedis.restoreStock(goodsId);
                } catch (Exception e) {
                    log.error("秒杀 Redis 库存回补失败，需要对账 goodsId={} orderId={}", goodsId, order.getId(), e);
                }
            }
        });
        return true;
    }
}
