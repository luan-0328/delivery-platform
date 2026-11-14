package com.delivery.dispatch.mq;

import com.delivery.common.mq.constant.MqConstants;
import com.delivery.common.mq.message.DispatchTimeoutMsg;
import com.delivery.common.mq.message.MqMessage;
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
 * 一轮派单超时 → 扩大半径重派（接口文档 5.5）
 * <pre>
 * 5.4 / 5.5 发出的 DispatchTimeoutMsg → dispatch.delay.exchange → dispatch.delay.queue（没有消费者，队列 TTL 2 分钟）
 *        → 过期变成死信 → dispatch.dlx.exchange ─dispatch.timeout→ dispatch.timeout.queue → 这里
 * </pre>
 * 这就是"延迟消息"的原理：消息在一个没人消费的队列里待满 TTL，过期后被转发到真正的业务队列。
 * <p>
 * <b>这个类只负责收消息和 ACK</b>，业务逻辑都在 {@link DispatchService#handleRoundTimeout}（你来写）。
 * 参数含义、ACK 规则和 {@link OrderAcceptedListener} 一样。
 * <p>
 * 和 5.4 不同的一点：handleRoundTimeout 里拿不到订单锁（正好有骑手在抢这一单）会抛异常，
 * 这里第一次失败会重回队列，过一会儿再处理，一般第二次就能拿到锁了。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DispatchTimeoutListener {

    private final DispatchService dispatchService;

    @RabbitListener(queues = MqConstants.DISPATCH_TIMEOUT_QUEUE)
    public void onMessage(MqMessage<DispatchTimeoutMsg> message, Channel channel,
                          @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag,
                          @Header(AmqpHeaders.REDELIVERED) boolean redelivered) throws IOException {
        DispatchTimeoutMsg msg = message.getData();
        try {
            if (msg != null) {
                dispatchService.handleRoundTimeout(msg);
            }
            channel.basicAck(deliveryTag, false);
        } catch (Exception e) {
            boolean requeue = !redelivered;
            log.error("派单超时处理失败 messageId={} taskId={} orderId={} round={} requeue={}",
                    message.getMessageId(),
                    msg == null ? null : msg.getTaskId(),
                    msg == null ? null : msg.getOrderId(),
                    msg == null ? null : msg.getRound(),
                    requeue, e);
            channel.basicNack(deliveryTag, false, requeue);
        }
    }
}
