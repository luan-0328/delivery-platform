package com.delivery.order.config;

import com.delivery.common.mq.config.MqDeclarables;
import com.delivery.common.mq.constant.MqConstants;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * order-service 的 MQ 拓扑（开发文档 12.1、12.3）
 * <pre>
 * 下单 → order.delay.exchange ─order.delay→ order.delay.queue（TTL，无消费者）
 *      → 过期 → order.dlx.exchange ─order.timeout→ order.timeout.queue（本服务消费：超时取消）
 * 状态变更 → order.event.exchange（topic）：order.accepted / order.status.changed，由消费方绑定
 * 派单失败 → dispatch.event.exchange ─dispatch.failed→ order.dispatch.failed.queue（本服务消费：取消并退款）
 * 缺货     → merchant.event.exchange ─merchant.stock.shortage→ order.stock.shortage.queue（本服务消费：取消并退款）
 * 下单     → order.event.exchange ─order.stock.deduct→ merchant 落库扣减；取消 → order.stock.restore → merchant 回补
 * </pre>
 */
@Configuration
public class OrderMqConfig {

    /** 支付超时时间（分钟），调试时可在 yml 改成 1 */
    @Value("${delivery.order.pay-timeout-minutes:15}")
    private long payTimeoutMinutes;

    @Bean
    public Declarables orderTimeoutDeclarables() {
        DirectExchange delayExchange = new DirectExchange(MqConstants.ORDER_DELAY_EXCHANGE, true, false);
        Queue delayQueue = MqDeclarables.delayQueue(MqConstants.ORDER_DELAY_QUEUE, payTimeoutMinutes * 60_000,
                MqConstants.ORDER_DLX_EXCHANGE, MqConstants.ORDER_TIMEOUT_KEY);
        Binding delayBinding = BindingBuilder.bind(delayQueue).to(delayExchange).with(MqConstants.ORDER_DELAY_KEY);

        DirectExchange dlxExchange = new DirectExchange(MqConstants.ORDER_DLX_EXCHANGE, true, false);
        Queue timeoutQueue = MqDeclarables.businessQueue(MqConstants.ORDER_TIMEOUT_QUEUE);
        Binding timeoutBinding = BindingBuilder.bind(timeoutQueue).to(dlxExchange).with(MqConstants.ORDER_TIMEOUT_KEY);

        return new Declarables(delayExchange, delayQueue, delayBinding, dlxExchange, timeoutQueue, timeoutBinding);
    }

    @Bean
    public Declarables orderTimeoutErrorDeclarables() {
        return MqDeclarables.errorQueue(MqConstants.ORDER_TIMEOUT_QUEUE);
    }

    /** 派单失败：队列由消费方（本服务）声明并绑定到 dispatch-service 的事件交换机 */
    @Bean
    public Declarables dispatchFailedDeclarables() {
        TopicExchange eventExchange = new TopicExchange(MqConstants.DISPATCH_EVENT_EXCHANGE, true, false);
        Queue queue = MqDeclarables.businessQueue(MqConstants.ORDER_DISPATCH_FAILED_QUEUE);
        Binding binding = BindingBuilder.bind(queue).to(eventExchange).with(MqConstants.DISPATCH_FAILED_KEY);
        return new Declarables(eventExchange, queue, binding);
    }

    @Bean
    public Declarables dispatchFailedErrorDeclarables() {
        return MqDeclarables.errorQueue(MqConstants.ORDER_DISPATCH_FAILED_QUEUE);
    }

    /** 缺货取消：队列由消费方（本服务）声明并绑定到 merchant-service 的事件交换机 */
    @Bean
    public Declarables stockShortageDeclarables() {
        TopicExchange eventExchange = new TopicExchange(MqConstants.MERCHANT_EVENT_EXCHANGE, true, false);
        Queue queue = MqDeclarables.businessQueue(MqConstants.ORDER_STOCK_SHORTAGE_QUEUE);
        Binding binding = BindingBuilder.bind(queue).to(eventExchange).with(MqConstants.STOCK_SHORTAGE_KEY);
        return new Declarables(eventExchange, queue, binding);
    }

    @Bean
    public Declarables stockShortageErrorDeclarables() {
        return MqDeclarables.errorQueue(MqConstants.ORDER_STOCK_SHORTAGE_QUEUE);
    }

    /** 秒杀建单：Redis 扣完库存后发到这里，本服务消费 */
    @Bean
    public Declarables seckillOrderDeclarables() {
        DirectExchange exchange = new DirectExchange(MqConstants.SECKILL_EXCHANGE, true, false);
        Queue queue = MqDeclarables.businessQueue(MqConstants.SECKILL_ORDER_QUEUE);
        Binding binding = BindingBuilder.bind(queue).to(exchange).with(MqConstants.SECKILL_ORDER_KEY);
        return new Declarables(exchange, queue, binding);
    }

    @Bean
    public Declarables seckillOrderErrorDeclarables() {
        return MqDeclarables.errorQueue(MqConstants.SECKILL_ORDER_QUEUE);
    }

    /**
     * 订单事件交换机（本服务是生产方，先声明好，消费方没启动时消息也不会因为交换机不存在而丢）
     */
    @Bean
    public TopicExchange orderEventExchange() {
        return new TopicExchange(MqConstants.ORDER_EVENT_EXCHANGE, true, false);
    }
}
