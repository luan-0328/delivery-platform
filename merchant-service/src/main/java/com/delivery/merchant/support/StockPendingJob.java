package com.delivery.merchant.support;

import com.delivery.api.order.client.OrderClient;
import com.delivery.merchant.support.StockRedisSupport.Pending;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 预扣在途记录兜底（开发文档 11.5，相当于 TCC 框架里的"事务恢复"）
 * <p>
 * 正常情况下在途记录很快就没了：订单建成 → 落库扣减消息到达时删掉（Confirm）；订单没建成 → order-service 调 Cancel。
 * 留下来的只有两种：order-service 在 Cancel 之前挂了（或者 Cancel 调用失败），或者 RabbitMQ 不可用、扣减消息迟迟没到。
 * <p>
 * 超过 {@link #STALE_MILLIS} 的记录，问 order-service 订单在不在：
 * <ul>
 *     <li>在 → 订单建成了，只是消息还没到 → Confirm（删记录）。扣减消息之后到了照常落库，删一个不存在的 field 没影响；</li>
 *     <li>不在 → 订单没建成 → Cancel（还库存，并写状态 C，万一还有迟到的 Try 也不会再扣）；</li>
 *     <li>问不到（order-service 挂了、超时）→ <b>什么都不做</b>，下一轮再问。结果不确定时绝不 Cancel，否则订单其实在、库存却还回去了，就超卖了。</li>
 * </ul>
 * <b>为什么等 60 秒</b>：要确定建单事务已经结束（提交或回滚）了才能下结论。在途记录是 Try 时写的，order-service 拿到 Try 结果后
 * 马上开建单事务，事务超时 10 秒（OrderCreateTxService），Feign 读超时 5 秒，60 秒后一定结束了。
 * <p>
 * 多个实例同时跑没关系：Cancel 的 Lua 用 HDEL 判断，只有一个能真的加库存。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StockPendingJob {

    static final long STALE_MILLIS = 60_000;

    private final StockRedisSupport stockRedis;
    private final OrderClient orderClient;

    @Scheduled(fixedDelay = 10_000, initialDelay = 15_000)
    public void resolvePending() {
        long now = System.currentTimeMillis();
        for (Pending pending : stockRedis.listPending()) {
            if (now - pending.createdAt() < STALE_MILLIS) {
                continue;
            }
            Boolean exists;
            try {
                exists = orderClient.exists(pending.orderId()).unwrap();
            } catch (Exception e) {
                log.warn("查询订单是否存在失败，下一轮再处理预扣在途记录 orderId={} reason={}", pending.orderId(), e.toString());
                continue;
            }
            if (Boolean.TRUE.equals(exists)) {
                stockRedis.confirm(pending.orderId());
                log.warn("预扣在途记录补确认（订单已存在，落库扣减消息还没到）orderId={}", pending.orderId());
            } else if (stockRedis.cancel(pending.orderId(), pending.merchantId(), pending.items()) == 1) {
                log.warn("预扣在途记录补取消（订单不存在）orderId={} items={}", pending.orderId(), pending.items());
            }
        }
    }
}
