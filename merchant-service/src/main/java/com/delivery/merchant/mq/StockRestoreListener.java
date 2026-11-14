package com.delivery.merchant.mq;

import com.delivery.common.mq.constant.MqConstants;
import com.delivery.common.mq.message.MqMessage;
import com.delivery.common.mq.message.StockRestoreMsg;
import com.delivery.merchant.service.StockService;
import com.delivery.merchant.support.StockRedisSupport;
import com.rabbitmq.client.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 回补库存消费者（接口文档 7.5）：订单取消、商户拒单、超时取消、缺货取消后，order-service 通过本地消息表发来
 * <pre>
 * 1. StockService#restoreInDb（事务）：MySQL 回补 + 写回补流水，返回要加回 Redis 的商品
 * 2. 事务提交后加回 Redis（Lua，带回补标记）
 * 3. 都成功才 ACK
 * </pre>
 * <b>两步各自幂等</b>：MySQL 靠 t_stock_log 唯一键，Redis 靠 stock:restored:{orderId} 标记。
 * 第 1 步提交后服务挂了、第 2 步没做：消息没 ACK 会重投，第 1 步发现已经回补过直接跳过，第 2 步补上。
 * <p>
 * 手动 ACK：第一次失败重回队列再试一次；再失败进 merchant.stock.restore.queue.error 人工处理。
 * 不要一直重回队列：一条永远失败的消息会被无限循环投递，把消费者占满。
 * 消费线程里没有登录用户，不要调用 UserContext。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StockRestoreListener {

    private final StockService stockService;
    private final StockRedisSupport stockRedis;

    @RabbitListener(queues = MqConstants.MERCHANT_STOCK_RESTORE_QUEUE)
    public void onMessage(MqMessage<StockRestoreMsg> message, Channel channel,
                          @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag,
                          @Header(AmqpHeaders.REDELIVERED) boolean redelivered) throws IOException {
        StockRestoreMsg msg = message.getData();
        try {
            StockService.RedisRestore redisRestore = stockService.restoreInDb(msg);
            boolean redisRestored = false;
            if (redisRestore.merchantId() != null) {
                redisRestored = stockRedis.restore(msg.getOrderId(), redisRestore.merchantId(), redisRestore.items());
            }
            channel.basicAck(deliveryTag, false);
            log.info("回补库存完成 messageId={} orderId={} redisItems={} redisRestored={}", message.getMessageId(),
                    msg.getOrderId(), redisRestore.items().size(), redisRestored);
        } catch (Exception e) {
            // redelivered = true 说明已经重回过一次队列了，这次直接进失败队列
            boolean requeue = !redelivered;
            log.error("回补库存失败 messageId={} orderId={} requeue={}", message.getMessageId(),
                    msg == null ? null : msg.getOrderId(), requeue, e);
            channel.basicNack(deliveryTag, false, requeue);
        }
    }
}
