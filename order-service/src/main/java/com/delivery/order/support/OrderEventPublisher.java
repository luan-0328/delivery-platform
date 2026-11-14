package com.delivery.order.support;

import com.delivery.common.mq.constant.MqConstants;
import com.delivery.common.mq.message.OrderAcceptedMsg;
import com.delivery.common.mq.message.OrderTimeoutMsg;
import com.delivery.common.redis.constant.RedisKeys;
import com.delivery.order.entity.Order;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.Instant;

/**
 * 订单的所有对外消息，以及状态变化后要做的事（接口文档 3.0"每次状态变化都要做的 4 件事"的第 3、4 步）。
 * <p>
 * <b>所有消息都走本地消息表</b>（{@link LocalMessageSender}），和订单数据在同一个事务里写入，提交后发出，发不出去定时重发：
 * <ul>
 *     <li>order.accepted 丢了：订单永远停在"待骑手接单"，没人派单；</li>
 *     <li>支付超时消息丢了：未支付的订单永远不会被取消，库存一直被占着。</li>
 * </ul>
 * 这几种都不能接受，所以不用"提交后直接发"。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderEventPublisher {

    /** 本地消息的业务类型 */
    public static final String BIZ_ORDER_ACCEPTED = "ORDER_ACCEPTED";
    public static final String BIZ_PAY_TIMEOUT = "ORDER_PAY_TIMEOUT";

    /** 延迟双删的第二次删除间隔 */
    private static final Duration SECOND_DELETE_DELAY = Duration.ofSeconds(1);

    private final LocalMessageSender localMessageSender;
    private final StringRedisTemplate stringRedisTemplate;
    /** @EnableScheduling 后 Spring Boot 自动提供的线程池调度器，用来延迟执行第二次删除，不阻塞当前请求 */
    private final TaskScheduler taskScheduler;

    /**
     * 状态变化后要做的事。<b>必须在 @Transactional 方法里调用</b>（所有改状态的方法都是）。
     * <p>
     * 目前只做一件事：事务提交后延迟双删详情缓存。
     * <p>
     * 以前这里还会广播 order.status.changed，给 rider-service 维护骑手"空闲 / 配送中"。
     * 改成多单模式后，骑手手上有几单直接从订单表数，rider-service 不再订阅，这条广播暂时没有任何订阅方，所以先不发：
     * 没人订阅还发的话，消息路由不到队列会被退回，本地消息表会一直重试直到标为失败。
     * 以后有订阅方（比如通知服务）时，在这里用 localMessageSender.save(...) 发 OrderStatusChangedMsg（7.3）即可。
     */
    public void statusChanged(Long orderId) {
        afterCommit(() -> evictDetailCacheTwice(orderId));
    }

    /**
     * 3.7 商户接单：通知 dispatch-service 开始派单（7.2）。商户、收货人信息直接用订单上的快照。
     * <b>必须在 @Transactional 方法里调用。</b>
     */
    public void orderAccepted(Order order) {
        OrderAcceptedMsg msg = new OrderAcceptedMsg();
        msg.setOrderId(order.getId());
        msg.setMerchantId(order.getMerchantId());
        msg.setMerchantName(order.getMerchantName());
        msg.setMerchantAddress(order.getMerchantAddress());
        msg.setMerchantLng(order.getMerchantLng());
        msg.setMerchantLat(order.getMerchantLat());
        msg.setReceiverAddress(order.getReceiverAddress());
        msg.setReceiverLng(order.getReceiverLng());
        msg.setReceiverLat(order.getReceiverLat());
        msg.setDeliveryFee(order.getDeliveryFee());
        localMessageSender.save(BIZ_ORDER_ACCEPTED, order.getId(),
                MqConstants.ORDER_EVENT_EXCHANGE, MqConstants.ORDER_ACCEPTED_KEY, msg);
    }

    /**
     * 3.1 下单、秒杀建单：支付超时消息（7.1）和订单同一个本地事务写入，提交后自动发出。
     * <b>必须在事务里调用。</b>
     */
    public void payTimeoutInLocalTx(Long orderId) {
        OrderTimeoutMsg msg = new OrderTimeoutMsg();
        msg.setOrderId(orderId);
        localMessageSender.save(BIZ_PAY_TIMEOUT, orderId,
                MqConstants.ORDER_DELAY_EXCHANGE, MqConstants.ORDER_DELAY_KEY, msg);
    }

    /**
     * 延迟双删：提交后马上删一次，{@link #SECOND_DELETE_DELAY} 后再删一次。
     * <p>
     * 只删一次会漏掉这种并发：
     * <pre>
     * 请求 A（查详情）：缓存没命中 → 从库里读到旧状态 10
     * 请求 B（支付）：  改成 20 → 提交 → 删缓存
     * 请求 A：          把旧状态 10 写进缓存     ← 只删一次的话，旧数据要等 10 分钟 TTL 才过期
     * </pre>
     * 第二次删除就是为了删掉 A 写进去的旧数据。延迟要比"读库 + 写缓存"的耗时长（一般几毫秒到几十毫秒），这里取 1 秒。
     * <p>
     * 局限：服务恰好在这 1 秒内重启，第二次删除就丢了，最坏还是靠 10 分钟 TTL 兜底。
     * 如果以后发现还是会读到旧数据，再升级成"缓存带版本号，只允许新版本覆盖旧版本"。
     */
    private void evictDetailCacheTwice(Long orderId) {
        String key = RedisKeys.orderDetail(orderId);
        stringRedisTemplate.delete(key);
        taskScheduler.schedule(() -> runQuietly(() -> stringRedisTemplate.delete(key)),
                Instant.now().plus(SECOND_DELETE_DELAY));
    }

    /**
     * 有本地事务时注册到"提交之后"执行；没有事务时直接执行。
     * 回调里抛异常不会影响已经提交的事务，所以这里 catch 住只记日志。
     */
    private void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    runQuietly(action);
                }
            });
        } else {
            runQuietly(action);
        }
    }

    private void runQuietly(Runnable action) {
        try {
            action.run();
        } catch (Exception e) {
            log.error("订单事务提交后的操作失败（删缓存）", e);
        }
    }
}
