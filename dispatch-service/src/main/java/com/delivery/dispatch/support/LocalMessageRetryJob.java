package com.delivery.dispatch.support;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.delivery.dispatch.entity.LocalMessage;
import com.delivery.dispatch.mapper.LocalMessageMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 本地消息重发（定时任务，DispatchApplication 上已加 @EnableScheduling）
 * <p>
 * 每 10 秒扫一次"待发送且到了重发时间"的消息：
 * <ul>
 *     <li>先把 retry_count + 1、next_retry_time 往后推（退避：30s、60s、120s……最多 10 分钟），再发；</li>
 *     <li>超过 {@link #MAX_RETRY} 次标为失败，打 error 日志，需要人工处理（比如 RabbitMQ 长时间不可用）。</li>
 * </ul>
 * 多个 dispatch-service 实例同时跑会重复发，消费端是幂等的，所以没关系；
 * "先推迟下次重发时间、再发"的条件更新也让多个实例基本不会同时抢到同一条。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LocalMessageRetryJob {

    private static final int MAX_RETRY = 10;
    private static final int BATCH_SIZE = 100;
    private static final long BASE_DELAY_SECONDS = 30;
    private static final long MAX_DELAY_SECONDS = 600;

    private final LocalMessageMapper localMessageMapper;
    private final LocalMessageSender localMessageSender;

    @Scheduled(fixedDelay = 10_000, initialDelay = 30_000)
    public void resendPending() {
        LocalDateTime now = LocalDateTime.now();
        List<LocalMessage> messages = localMessageMapper.selectList(Wrappers.<LocalMessage>lambdaQuery()
                .eq(LocalMessage::getStatus, LocalMessage.STATUS_PENDING)
                .le(LocalMessage::getNextRetryTime, now)
                .orderByAsc(LocalMessage::getNextRetryTime)
                .last("LIMIT " + BATCH_SIZE));

        for (LocalMessage message : messages) {
            int retry = message.getRetryCount() + 1;

            if (retry > MAX_RETRY) {
                LocalMessage failed = new LocalMessage();
                failed.setStatus(LocalMessage.STATUS_FAILED);
                localMessageMapper.update(failed, Wrappers.<LocalMessage>lambdaUpdate()
                        .eq(LocalMessage::getId, message.getId())
                        .eq(LocalMessage::getStatus, LocalMessage.STATUS_PENDING));
                log.error("本地消息超过最大重试次数，需要人工处理 messageId={} bizType={} bizKey={}",
                        message.getMessageId(), message.getBizType(), message.getBizKey());
                continue;
            }

            // 先占住这条：条件是 retry_count 还是刚才读到的值，别的实例已经处理过就更新不到，跳过
            // 退避：第 1 次重发后隔 30 秒，之后每次翻倍，最多 10 分钟
            long delay = Math.min(BASE_DELAY_SECONDS << (retry - 1), MAX_DELAY_SECONDS);
            LocalMessage claim = new LocalMessage();
            claim.setRetryCount(retry);
            claim.setNextRetryTime(now.plusSeconds(delay));
            int rows = localMessageMapper.update(claim, Wrappers.<LocalMessage>lambdaUpdate()
                    .eq(LocalMessage::getId, message.getId())
                    .eq(LocalMessage::getStatus, LocalMessage.STATUS_PENDING)
                    .eq(LocalMessage::getRetryCount, message.getRetryCount()));
            if (rows == 0) {
                continue;
            }
            log.info("重发本地消息 messageId={} bizType={} bizKey={} retry={}",
                    message.getMessageId(), message.getBizType(), message.getBizKey(), retry);
            localMessageSender.trySend(message);
        }
    }
}
