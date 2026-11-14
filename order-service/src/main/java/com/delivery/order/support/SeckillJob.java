package com.delivery.order.support;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.delivery.order.entity.SeckillGoods;
import com.delivery.order.mapper.SeckillGoodsMapper;
import com.delivery.order.service.SeckillService;
import com.delivery.order.support.SeckillRedisSupport.PendingRecord;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 秒杀定时任务：补发消息、补预热。思路和 {@link LocalMessageRetryJob} 一样，只是消息存在 Redis 里。
 * 多个实例同时跑会重复发，消费端靠唯一索引幂等，没关系。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SeckillJob {

    private static final int MAX_RETRY = 10;
    private static final long BASE_DELAY_MILLIS = 30_000;
    private static final long MAX_DELAY_MILLIS = 600_000;

    private final SeckillRedisSupport seckillRedis;
    private final SeckillService seckillService;
    private final SeckillGoodsMapper seckillGoodsMapper;

    /** Lua 成功了但消息没发出去（服务崩溃、MQ 不可用），或者消费失败进了死信：从待发 Hash 里补发 */
    @Scheduled(fixedDelay = 5_000, initialDelay = 10_000)
    public void resendPending() {
        long now = System.currentTimeMillis();
        for (PendingRecord record : seckillRedis.listPending()) {
            if (record.nextRetryAt() > now) {
                continue;
            }
            int retry = record.retry() + 1;
            if (retry > MAX_RETRY) {
                // 留在 Hash 里等人工处理，推到很久以后，避免每次都打日志
                log.error("秒杀消息超过最大重试次数，需要人工处理 orderId={} goodsId={}",
                        record.msg().getOrderId(), record.msg().getSeckillGoodsId());
                seckillRedis.updatePending(new PendingRecord(record.msg(), record.retry(), Long.MAX_VALUE));
                continue;
            }
            long delay = Math.min(BASE_DELAY_MILLIS << (retry - 1), MAX_DELAY_MILLIS);
            seckillRedis.updatePending(new PendingRecord(record.msg(), retry, now + delay));
            log.warn("秒杀消息补发 orderId={} retry={}", record.msg().getOrderId(), retry);
            seckillService.publish(record.msg());
        }
    }

    /** 创建时预热失败、Redis 重启丢数据：把还没结束的活动补回 Redis */
    @Scheduled(fixedDelay = 30_000, initialDelay = 5_000)
    public void preheat() {
        seckillGoodsMapper.selectList(Wrappers.<SeckillGoods>lambdaQuery()
                        .gt(SeckillGoods::getEndTime, LocalDateTime.now()))
                .forEach(seckillRedis::preheatIfAbsent);
    }
}
