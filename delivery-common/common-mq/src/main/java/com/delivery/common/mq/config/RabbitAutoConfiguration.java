package com.delivery.common.mq.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.amqp.RabbitTemplateCustomizer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * RabbitMQ 公共配置
 * <ul>
 *     <li>消息体用 JSON（不用 JDK 序列化），发送和 @RabbitListener 接收都会用这个转换器；</li>
 *     <li>生产者确认：没到交换机、路由不到队列都会打 error 日志（yml 已开启 publisher-confirm / returns）。</li>
 * </ul>
 * 发送示例：
 * <pre>
 * rabbitTemplate.convertAndSend(MqConstants.ORDER_DELAY_EXCHANGE, MqConstants.ORDER_DELAY_KEY,
 *         MqMessage.of(orderId, new OrderTimeoutMsg(orderId)),
 *         new CorrelationData(messageId));
 * </pre>
 */
@Slf4j
@AutoConfiguration
public class RabbitAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(MessageConverter.class)
    public MessageConverter rabbitMessageConverter() {
        ObjectMapper objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter(objectMapper);
        // 每条消息带上唯一 messageId，消费端可从 MessageProperties 取
        converter.setCreateMessageIds(true);
        return converter;
    }

    @Bean
    public RabbitTemplateCustomizer reliableRabbitTemplateCustomizer() {
        return template -> {
            template.setConfirmCallback((correlationData, ack, cause) -> {
                if (!ack) {
                    log.error("MQ 消息未到达交换机 id={} cause={}",
                            correlationData == null ? null : correlationData.getId(), cause);
                }
            });
            template.setReturnsCallback(returned -> log.error("MQ 消息路由不到队列 exchange={} routingKey={} replyText={}",
                    returned.getExchange(), returned.getRoutingKey(), returned.getReplyText()));
        };
    }
}
