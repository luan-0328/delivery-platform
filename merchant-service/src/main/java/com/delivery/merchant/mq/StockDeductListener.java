package com.delivery.merchant.mq;

import com.delivery.common.mq.constant.MqConstants;
import com.delivery.common.mq.message.MqMessage;
import com.delivery.common.mq.message.StockDeductMsg;
import com.delivery.merchant.service.StockService;
import com.delivery.merchant.support.StockRedisSupport;
import com.delivery.merchant.support.StockShortagePublisher;
import com.rabbitmq.client.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 落库扣减消费者（接口文档 7.8）：下单成功后 order-service 通过本地消息表发来，把 Redis 的预扣落到 MySQL。
 * 这条消息同时是下单预扣 TCC 的 <b>Confirm</b>：它只在建单事务提交后才会发出，收到就说明订单确实建成了。
 * <pre>
 * 1. StockService#deductInDb（事务）：MySQL 扣减 + 写扣减流水，幂等
 * 2. Confirm：删掉 Redis 在途记录（失败只打日志，StockPendingJob 查到订单存在后会再删）
 * 3. 有缺货 → 同步发缺货消息给 order-service（7.9），发不出去就抛异常
 * 4. 都成功才 ACK
 * </pre>
 * 第 2 步失败时 nack 重投：第 1 步再执行一次只会查到已有流水、原样返回"缺货"，然后再发一次缺货消息。
 * <p>
 * 手动 ACK：第一次失败重回队列再试一次；再失败进 merchant.stock.deduct.queue.error 人工处理。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StockDeductListener {

    private final StockService stockService;
    private final StockShortagePublisher shortagePublisher;
    private final StockRedisSupport stockRedis;

    @RabbitListener(queues = MqConstants.MERCHANT_STOCK_DEDUCT_QUEUE)
    public void onMessage(MqMessage<StockDeductMsg> message, Channel channel,
                          @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag,
                          @Header(AmqpHeaders.REDELIVERED) boolean redelivered) throws IOException {
        StockDeductMsg msg = message.getData();
        try {
            boolean shortage = stockService.deductInDb(msg);
            confirmQuietly(msg.getOrderId());
            if (shortage) {
                shortagePublisher.publish(msg.getOrderId());
            }
            channel.basicAck(deliveryTag, false);
            log.info("落库扣减完成 messageId={} orderId={} shortage={}", message.getMessageId(), msg.getOrderId(), shortage);
        } catch (Exception e) {
            boolean requeue = !redelivered;
            log.error("落库扣减失败 messageId={} orderId={} requeue={}", message.getMessageId(),
                    msg == null ? null : msg.getOrderId(), requeue, e);
            channel.basicNack(deliveryTag, false, requeue);
        }
    }

    /** 在事务提交之后做：Redis 不跟着数据库回滚，放在事务里的话删了记录、数据库却回滚了，就对不上了 */
    private void confirmQuietly(Long orderId) {
        try {
            stockRedis.confirm(orderId);
        } catch (Exception e) {
            log.warn("删除预扣在途记录失败，交给定时任务 orderId={}", orderId, e);
        }
    }
}
