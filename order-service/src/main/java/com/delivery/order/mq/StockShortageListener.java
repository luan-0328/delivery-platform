package com.delivery.order.mq;

import com.delivery.common.mq.constant.MqConstants;
import com.delivery.common.mq.message.MqMessage;
import com.delivery.common.mq.message.StockShortageMsg;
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
 * 缺货自动取消（接口文档 3.16）
 * <pre>
 * merchant-service 落库扣减发现 MySQL 不够 → merchant.event.exchange → order.stock.shortage.queue → 这里
 * </pre>
 * 幂等靠 {@link OrderService#cancelByStockShortage} 里的条件更新，重复消息直接跳过。
 * <p>
 * 手动 ACK：成功 → ack；第一次失败 → 重回队列再试一次；再失败 → 进 order.stock.shortage.queue.error 人工处理。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StockShortageListener {

    private final OrderService orderService;

    @RabbitListener(queues = MqConstants.ORDER_STOCK_SHORTAGE_QUEUE)
    public void onMessage(MqMessage<StockShortageMsg> message, Channel channel,
                          @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag,
                          @Header(AmqpHeaders.REDELIVERED) boolean redelivered) throws IOException {
        Long orderId = message.getData() == null ? null : message.getData().getOrderId();
        try {
            if (orderId != null) {
                orderService.cancelByStockShortage(orderId);
            }
            channel.basicAck(deliveryTag, false);
        } catch (Exception e) {
            boolean requeue = !redelivered;
            log.error("缺货取消订单失败 messageId={} orderId={} requeue={}", message.getMessageId(), orderId, requeue, e);
            channel.basicNack(deliveryTag, false, requeue);
        }
    }
}
