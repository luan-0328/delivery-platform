package com.delivery.merchant.support;

import com.delivery.common.mq.constant.MqConstants;
import com.delivery.common.mq.message.MqMessage;
import com.delivery.common.mq.message.StockShortageMsg;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 发缺货消息（接口文档 7.9）。<b>同步等 Broker 确认</b>，没确认就抛异常。
 * <p>
 * merchant-service 没有本地消息表，靠"消费者先不 ACK"来保证不丢：
 * StockDeductListener 落库后调这里，发送失败抛异常 → 扣减消息 nack 重投 → 落库已经做过（流水幂等），
 * 但会按流水再算出"缺货"，再发一次。所以缺货消息可能重复，order-service 那边的条件更新是幂等的。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StockShortagePublisher {

    private static final long CONFIRM_TIMEOUT_SECONDS = 5;

    private final RabbitTemplate rabbitTemplate;

    public void publish(Long orderId) throws Exception {
        CorrelationData correlation = new CorrelationData(UUID.randomUUID().toString());
        rabbitTemplate.convertAndSend(MqConstants.MERCHANT_EVENT_EXCHANGE, MqConstants.STOCK_SHORTAGE_KEY,
                MqMessage.of(orderId, new StockShortageMsg(orderId)), correlation);
        CorrelationData.Confirm confirm = correlation.getFuture().get(CONFIRM_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        // ack = 到了交换机；getReturned() != null = 路由不到队列（order-service 还没声明队列）
        if (!confirm.isAck() || correlation.getReturned() != null) {
            throw new IllegalStateException("缺货消息发送失败 orderId=" + orderId + " reason="
                    + (confirm.isAck() ? "returned" : confirm.getReason()));
        }
        log.warn("已通知 order-service 缺货取消 orderId={}", orderId);
    }
}
