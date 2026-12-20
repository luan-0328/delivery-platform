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

/** 在订单事务中登记外发消息，并在订单状态提交后清理详情缓存。 */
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

    /** 订单状态提交后立即删除详情缓存，1 秒后再删一次。 */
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
