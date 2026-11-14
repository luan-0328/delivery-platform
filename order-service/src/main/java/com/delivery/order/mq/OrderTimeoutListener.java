package com.delivery.order.mq;

import com.delivery.common.mq.constant.MqConstants;
import com.delivery.common.mq.message.MqMessage;
import com.delivery.common.mq.message.OrderTimeoutMsg;
import com.delivery.order.service.OrderService;
import com.rabbitmq.client.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 支付超时自动取消（接口文档 3.13）
 * <pre>
 * 下单 → order.delay.exchange → order.delay.queue（没有消费者，队列 TTL 15 分钟）
 *      → 过期变成死信 → order.dlx.exchange → order.timeout.queue → 这里
 * </pre>
 * 幂等靠 {@link OrderService#cancelByTimeout} 里的条件更新（WHERE status = 10），重复消息直接跳过。
 * <p>
 * 手动 ACK：成功（包括"订单已支付，跳过"）→ ack；第一次失败 → 重回队列再试一次；再失败 → 进 order.timeout.queue.error 人工处理。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderTimeoutListener {

    private final OrderService orderService;

    @RabbitListener(queues = MqConstants.ORDER_TIMEOUT_QUEUE)
    public void onMessage(MqMessage<OrderTimeoutMsg> message, Channel channel,
                          @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag,
                          @Header(AmqpHeaders.REDELIVERED) boolean redelivered) throws IOException {
        Long orderId = message.getData() == null ? null : message.getData().getOrderId();
        try {
            if (orderId != null) {
                orderService.cancelByTimeout(orderId);
            }
            channel.basicAck(deliveryTag, false);
        } catch (Exception e) {
            boolean requeue = !redelivered;
            log.error("支付超时取消失败 messageId={} orderId={} requeue={}", message.getMessageId(), orderId, requeue, e);
            channel.basicNack(deliveryTag, false, requeue);
        }
    }
}
