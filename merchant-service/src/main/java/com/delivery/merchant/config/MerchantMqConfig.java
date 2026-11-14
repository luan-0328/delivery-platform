package com.delivery.merchant.config;

import com.delivery.common.mq.config.MqDeclarables;
import com.delivery.common.mq.constant.MqConstants;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * merchant-service 的 MQ 拓扑（队列由消费方声明）
 * <pre>
 * order.event.exchange ─order.stock.deduct── → merchant.stock.deduct.queue（本服务消费：Redis 预扣落到 MySQL）
 *                      ─order.stock.restore─ → merchant.stock.restore.queue（本服务消费：回补 MySQL + Redis）
 *                         消费失败 nack → xxx.queue.error（人工处理）
 *
 * merchant.event.exchange ─merchant.stock.shortage→ order.stock.shortage.queue（本服务发，order-service 声明队列并消费）
 * </pre>
 */
@Configuration
public class MerchantMqConfig {

    @Bean
    public Declarables stockRestoreDeclarables() {
        TopicExchange eventExchange = new TopicExchange(MqConstants.ORDER_EVENT_EXCHANGE, true, false);
        Queue queue = MqDeclarables.businessQueue(MqConstants.MERCHANT_STOCK_RESTORE_QUEUE);
        Binding binding = BindingBuilder.bind(queue).to(eventExchange).with(MqConstants.ORDER_STOCK_RESTORE_KEY);
        return new Declarables(eventExchange, queue, binding);
    }

    @Bean
    public Declarables stockRestoreErrorDeclarables() {
        return MqDeclarables.errorQueue(MqConstants.MERCHANT_STOCK_RESTORE_QUEUE);
    }

    @Bean
    public Declarables stockDeductDeclarables() {
        TopicExchange eventExchange = new TopicExchange(MqConstants.ORDER_EVENT_EXCHANGE, true, false);
        Queue queue = MqDeclarables.businessQueue(MqConstants.MERCHANT_STOCK_DEDUCT_QUEUE);
        Binding binding = BindingBuilder.bind(queue).to(eventExchange).with(MqConstants.ORDER_STOCK_DEDUCT_KEY);
        return new Declarables(eventExchange, queue, binding);
    }

    @Bean
    public Declarables stockDeductErrorDeclarables() {
        return MqDeclarables.errorQueue(MqConstants.MERCHANT_STOCK_DEDUCT_QUEUE);
    }

    /** 本服务是缺货消息的生产方，先把交换机声明好 */
    @Bean
    public TopicExchange merchantEventExchange() {
        return new TopicExchange(MqConstants.MERCHANT_EVENT_EXCHANGE, true, false);
    }
}
