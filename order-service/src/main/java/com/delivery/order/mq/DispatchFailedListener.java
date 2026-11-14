package com.delivery.order.mq;

import com.delivery.common.mq.constant.MqConstants;
import com.delivery.common.mq.message.DispatchFailedMsg;
import com.delivery.common.mq.message.MqMessage;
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
 * 派单失败自动取消并退款（接口文档 3.14）
 * <pre>
 * dispatch-service 超过最大轮数 → 本地消息表 → dispatch.event.exchange → order.dispatch.failed.queue → 这里
 * </pre>
 * 幂等靠 {@link OrderService#cancelByDispatchFailed} 里的条件更新（WHERE status = 30），重复消息直接跳过。
 * <p>
 * 手动 ACK：成功 → ack；第一次失败 → 重回队列再试一次；再失败 → 进 order.dispatch.failed.queue.error 人工处理。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DispatchFailedListener {

    private final OrderService orderService;

    @RabbitListener(queues = MqConstants.ORDER_DISPATCH_FAILED_QUEUE)
    public void onMessage(MqMessage<DispatchFailedMsg> message, Channel channel,
                          @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag,
                          @Header(AmqpHeaders.REDELIVERED) boolean redelivered) throws IOException {
        Long orderId = message.getData() == null ? null : message.getData().getOrderId();
        try {
            if (orderId != null) {
                orderService.cancelByDispatchFailed(orderId);
            }
            channel.basicAck(deliveryTag, false);
        } catch (Exception e) {
            boolean requeue = !redelivered;
            log.error("派单失败取消订单失败 messageId={} orderId={} requeue={}", message.getMessageId(), orderId, requeue, e);
            channel.basicNack(deliveryTag, false, requeue);
        }
    }
}
