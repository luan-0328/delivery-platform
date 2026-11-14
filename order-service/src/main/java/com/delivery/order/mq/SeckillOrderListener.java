package com.delivery.order.mq;

import com.delivery.common.mq.constant.MqConstants;
import com.delivery.common.mq.message.MqMessage;
import com.delivery.common.mq.message.SeckillOrderMsg;
import com.delivery.order.service.SeckillService;
import com.rabbitmq.client.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 秒杀建单（接口文档 3.15）。
 * <p>
 * concurrency 就是削峰的旋钮：抢购瞬间的流量由 Redis 接住，数据库只按这几个线程的速度写。
 * <p>
 * 手动 ACK：第一次失败重回队列，再失败进 seckill.order.queue.error；待发消息还在 Redis 里，定时任务之后还会补发。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SeckillOrderListener {

    private final SeckillService seckillService;

    @RabbitListener(queues = MqConstants.SECKILL_ORDER_QUEUE, concurrency = "4")
    public void onMessage(MqMessage<SeckillOrderMsg> message, Channel channel,
                          @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag,
                          @Header(AmqpHeaders.REDELIVERED) boolean redelivered) throws IOException {
        try {
            if (message.getData() != null) {
                seckillService.createOrder(message.getData());
            }
            channel.basicAck(deliveryTag, false);
        } catch (Exception e) {
            boolean requeue = !redelivered;
            log.error("秒杀建单失败 messageId={} bizKey={} requeue={}", message.getMessageId(), message.getBizKey(), requeue, e);
            channel.basicNack(deliveryTag, false, requeue);
        }
    }
}
