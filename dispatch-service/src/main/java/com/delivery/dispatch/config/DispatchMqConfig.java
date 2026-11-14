package com.delivery.dispatch.config;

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
 * dispatch-service 的 MQ 拓扑
 * <pre>
 * order.event.exchange ─order.accepted→ dispatch.order.accepted.queue（本服务消费：创建派单任务）
 * 派单后 → dispatch.delay.exchange ─dispatch.delay→ dispatch.delay.queue（TTL，无消费者）
 *        → 过期 → dispatch.dlx.exchange ─dispatch.timeout→ dispatch.timeout.queue（本服务消费：扩大范围重派）
 * 超过最大轮数 → dispatch.event.exchange ─dispatch.failed→ order.dispatch.failed.queue（order-service 声明并消费）
 * </pre>
 */
@Configuration
public class DispatchMqConfig {

    /** 每轮派单等待时间（秒） */
    @Value("${delivery.dispatch.round-timeout-seconds:120}")
    private long roundTimeoutSeconds;

    @Bean
    public Declarables orderAcceptedDeclarables() {
        TopicExchange eventExchange = new TopicExchange(MqConstants.ORDER_EVENT_EXCHANGE, true, false);
        Queue queue = MqDeclarables.businessQueue(MqConstants.DISPATCH_ORDER_ACCEPTED_QUEUE);
        Binding binding = BindingBuilder.bind(queue).to(eventExchange).with(MqConstants.ORDER_ACCEPTED_KEY);
        return new Declarables(eventExchange, queue, binding);
    }

    @Bean
    public Declarables dispatchTimeoutDeclarables() {
        DirectExchange delayExchange = new DirectExchange(MqConstants.DISPATCH_DELAY_EXCHANGE, true, false);
        Queue delayQueue = MqDeclarables.delayQueue(MqConstants.DISPATCH_DELAY_QUEUE, roundTimeoutSeconds * 1000,
                MqConstants.DISPATCH_DLX_EXCHANGE, MqConstants.DISPATCH_TIMEOUT_KEY);
        Binding delayBinding = BindingBuilder.bind(delayQueue).to(delayExchange).with(MqConstants.DISPATCH_DELAY_KEY);

        DirectExchange dlxExchange = new DirectExchange(MqConstants.DISPATCH_DLX_EXCHANGE, true, false);
        Queue timeoutQueue = MqDeclarables.businessQueue(MqConstants.DISPATCH_TIMEOUT_QUEUE);
        Binding timeoutBinding = BindingBuilder.bind(timeoutQueue).to(dlxExchange).with(MqConstants.DISPATCH_TIMEOUT_KEY);

        return new Declarables(delayExchange, delayQueue, delayBinding, dlxExchange, timeoutQueue, timeoutBinding);
    }

    /** 派单事件交换机（本服务是生产方，先声明好；队列由消费方 order-service 声明和绑定） */
    @Bean
    public TopicExchange dispatchEventExchange() {
        return new TopicExchange(MqConstants.DISPATCH_EVENT_EXCHANGE, true, false);
    }

    @Bean
    public Declarables orderAcceptedErrorDeclarables() {
        return MqDeclarables.errorQueue(MqConstants.DISPATCH_ORDER_ACCEPTED_QUEUE);
    }

    @Bean
    public Declarables dispatchTimeoutErrorDeclarables() {
        return MqDeclarables.errorQueue(MqConstants.DISPATCH_TIMEOUT_QUEUE);
    }
}
