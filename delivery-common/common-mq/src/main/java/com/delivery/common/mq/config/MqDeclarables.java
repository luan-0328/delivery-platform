package com.delivery.common.mq.config;

import com.delivery.common.mq.constant.MqConstants;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;

/**
 * 队列声明工具，各服务的 XxxMqConfig 用它保证队列参数一致
 * <p>
 * 注意：队列参数（TTL、死信）一旦创建就不能改，改了要先去 RabbitMQ 控制台删掉旧队列，否则启动报 PRECONDITION_FAILED。
 */
public final class MqDeclarables {

    private MqDeclarables() {
    }

    /**
     * 业务队列：消费失败 basicNack(requeue=false) 后进入 error.dlx.exchange → {队列名}.error
     */
    public static Queue businessQueue(String name) {
        return QueueBuilder.durable(name)
                .deadLetterExchange(MqConstants.ERROR_DLX_EXCHANGE)
                .deadLetterRoutingKey(name)
                .build();
    }

    /**
     * 延迟队列：没有消费者，消息过期后转发到 dlxExchange / dlxRoutingKey。用队列级 TTL，不要用消息级 TTL
     */
    public static Queue delayQueue(String name, long ttlMillis, String dlxExchange, String dlxRoutingKey) {
        return QueueBuilder.durable(name)
                .ttl((int) ttlMillis)
                .deadLetterExchange(dlxExchange)
                .deadLetterRoutingKey(dlxRoutingKey)
                .build();
    }

    /**
     * 给业务队列配套的失败兜底队列 {队列名}.error 及其绑定
     */
    public static Declarables errorQueue(String businessQueue) {
        DirectExchange errorExchange = new DirectExchange(MqConstants.ERROR_DLX_EXCHANGE, true, false);
        Queue errorQueue = QueueBuilder.durable(MqConstants.errorQueue(businessQueue)).build();
        Binding binding = BindingBuilder.bind(errorQueue).to(errorExchange).with(businessQueue);
        return new Declarables(errorExchange, errorQueue, binding);
    }
}
