package com.delivery.dispatch.support;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.delivery.common.mq.message.MqMessage;
import com.delivery.dispatch.entity.LocalMessage;
import com.delivery.dispatch.mapper.LocalMessageMapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 可靠消息发送（本地消息表 / Outbox 模式，接口文档 5.0"延迟消息怎么发"）
 * <p>
 * 和 order-service 的 support/LocalMessageSender 是同一份代码（复制过来改了包名）。
 * 两个服务的库是分开的，各自有一张 t_local_message。以后可以把它抽到一个公共模块里。
 * <pre>
 * 业务事务里：  更新订单 + {@link #save} 插一条待发送消息       ← 同一个本地事务，要么都成功要么都没有
 * 事务提交后：  立即发一次 MQ（{@link #trySend}）
 *              Broker 确认收到、并且路由到了队列 → 标为已发送
 *              没确认 / 路由不到队列 / 发送抛异常 → 保持待发送
 * 定时任务：    {@link LocalMessageRetryJob} 每 10 秒扫一次到期的待发送消息，重发；超过次数标为失败，人工处理
 * </pre>
 * 消息可能发多次（比如 Broker 确认丢了又重发），所以<b>消费端必须幂等</b>。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LocalMessageSender {

    /** 插入后第一次重发前留的时间：提交后会立即发一次，给 Broker 确认留出余量，避免定时任务马上又发一遍 */
    private static final long FIRST_RETRY_DELAY_SECONDS = 30;

    private final LocalMessageMapper localMessageMapper;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    /**
     * 在业务事务里调用：插一条待发送消息，并注册"提交后立即发送"。
     * <b>必须在事务里调用</b>，否则就失去了"和业务数据一起提交"的意义。
     */
    public void save(String bizType, Object bizKey, String exchange, String routingKey, Object data) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("LocalMessageSender.save 必须在 @Transactional 方法里调用");
        }
        LocalMessage message = insert(bizType, bizKey, exchange, routingKey, data);

        // 提交后立即发一次；回滚了这条消息记录也一起没了，自然不会发
        TransactionSynchronizationManager.registerSynchronization(new org.springframework.transaction.support.TransactionSynchronization() {
            @Override
            public void afterCommit() {
                trySend(message);
            }
        });
    }

    /** 只插入一条待发送消息，不注册自动发送；{@link #save} 内部用 */
    private LocalMessage insert(String bizType, Object bizKey, String exchange, String routingKey, Object data) {
        LocalMessage message = new LocalMessage();
        message.setMessageId(UUID.randomUUID().toString());
        message.setBizType(bizType);
        message.setBizKey(String.valueOf(bizKey));
        message.setExchange(exchange);
        message.setRoutingKey(routingKey);
        message.setPayload(toJson(data));
        message.setStatus(LocalMessage.STATUS_PENDING);
        message.setRetryCount(0);
        message.setNextRetryTime(LocalDateTime.now().plusSeconds(FIRST_RETRY_DELAY_SECONDS));
        localMessageMapper.insert(message);
        return message;
    }

    /**
     * 发一次。不抛异常：失败了消息还是"待发送"，交给定时任务重发。
     * <p>
     * 结果要等 Broker 的确认回调才知道（异步，在 AMQP 的线程里执行），所以标记已发送写在回调里。
     */
    public void trySend(LocalMessage message) {
        try {
            JsonNode data = objectMapper.readTree(message.getPayload());
            // 用表里存的 messageId，重发时不变
            MqMessage<JsonNode> mqMessage = new MqMessage<>(message.getMessageId(), message.getBizKey(),
                    System.currentTimeMillis(), data);
            CorrelationData correlation = new CorrelationData(message.getMessageId());
            correlation.getFuture().whenComplete((confirm, ex) -> {
                // ack = 到达了交换机；getReturned() != null = 交换机路由不到任何队列（比如消费方还没启动、队列没声明），消息被退回
                if (ex == null && confirm != null && confirm.isAck() && correlation.getReturned() == null) {
                    markSent(message.getId());
                } else {
                    log.warn("本地消息发送未成功，等待重发 messageId={} bizType={} bizKey={} reason={}",
                            message.getMessageId(), message.getBizType(), message.getBizKey(),
                            ex != null ? ex.toString() : confirm != null ? confirm.getReason() : "returned");
                }
            });
            rabbitTemplate.convertAndSend(message.getExchange(), message.getRoutingKey(), mqMessage, correlation);
        } catch (Exception e) {
            log.warn("本地消息发送异常，等待重发 messageId={} reason={}", message.getMessageId(), e.toString());
        }
    }

    /** 条件更新：只把"待发送"改成"已发送"，确认回调重复到达也没关系 */
    private void markSent(Long id) {
        LocalMessage update = new LocalMessage();
        update.setStatus(LocalMessage.STATUS_SENT);
        localMessageMapper.update(update, Wrappers.<LocalMessage>lambdaUpdate()
                .eq(LocalMessage::getId, id)
                .eq(LocalMessage::getStatus, LocalMessage.STATUS_PENDING));
    }

    private String toJson(Object data) {
        try {
            return objectMapper.writeValueAsString(data);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("消息内容序列化失败", e);
        }
    }
}
