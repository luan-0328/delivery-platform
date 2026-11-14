package com.delivery.dispatch.mq;

import com.delivery.common.mq.constant.MqConstants;
import com.delivery.common.mq.message.MqMessage;
import com.delivery.common.mq.message.OrderAcceptedMsg;
import com.delivery.dispatch.service.DispatchService;
import com.rabbitmq.client.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 商户接单 → 建派单任务（接口文档 5.4）
 * <pre>
 * order-service 3.7 商户接单 → order.event.exchange ─order.accepted→ dispatch.order.accepted.queue → 这里
 * </pre>
 * <b>这个类只负责收消息和 ACK</b>，业务逻辑都在 {@link DispatchService#createTask}（你来写）。
 * <p>
 * 方法参数是怎么来的：
 * <ul>
 *     <li>{@code MqMessage<OrderAcceptedMsg> message}：消息体，JSON 转换器按这个参数的类型自动还原（发送端统一包了一层 MqMessage）；</li>
 *     <li>{@code Channel channel}：用来手动 ACK / NACK（application.yml 里配置了 acknowledge-mode: manual）；</li>
 *     <li>{@code deliveryTag}：这条消息在当前 channel 里的编号，ACK / NACK 时要告诉 RabbitMQ 是哪一条；</li>
 *     <li>{@code redelivered}：这条消息是不是被重新投递的（之前 NACK 重回过队列）。</li>
 * </ul>
 * ACK 规则（和 order-service、merchant-service 的消费者一样）：
 * <ul>
 *     <li>createTask 正常返回（包括"任务已存在"直接 return 的情况）→ basicAck，消息从队列删除；</li>
 *     <li>第一次抛异常 → basicNack 重回队列，再试一次；</li>
 *     <li>重回过还失败 → basicNack 不重回队列，进入 dispatch.order.accepted.queue.error，人工处理。
 *         不能一直重回队列：一条永远失败的消息会被无限循环投递。</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderAcceptedListener {

    private final DispatchService dispatchService;

    @RabbitListener(queues = MqConstants.DISPATCH_ORDER_ACCEPTED_QUEUE)
    public void onMessage(MqMessage<OrderAcceptedMsg> message, Channel channel,
                          @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag,
                          @Header(AmqpHeaders.REDELIVERED) boolean redelivered) throws IOException {
        OrderAcceptedMsg msg = message.getData();
        Long orderId = msg == null ? null : msg.getOrderId();
        try {
            if (msg != null) {
                dispatchService.createTask(msg);
            }
            channel.basicAck(deliveryTag, false);
            log.info("派单任务已创建 messageId={} orderId={}", message.getMessageId(), orderId);
        } catch (Exception e) {
            boolean requeue = !redelivered;
            log.error("创建派单任务失败 messageId={} orderId={} requeue={}", message.getMessageId(), orderId, requeue, e);
            channel.basicNack(deliveryTag, false, requeue);
        }
    }
}
