package com.delivery.order.support;

import com.delivery.common.mq.message.SeckillOrderMsg;
import com.delivery.common.redis.constant.RedisKeys;
import com.delivery.order.entity.SeckillGoods;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scripting.support.ResourceScriptSource;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

/**
 * 秒杀用到的 Redis 操作，都集中在这里（接口文档 3.15）
 * <pre>
 * seckill:goods:{id}   Hash   stock / start / end
 * seckill:users:{id}   Set    已抢用户
 * seckill:pending      Hash   orderId → 待发消息（Redis 版的本地消息表）
 * seckill:fail:{id}:{userId}  失败原因
 * </pre>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SeckillRedisSupport {

    /** Lua 的返回值 */
    public static final long BUY_OK = 0;
    public static final long BUY_SOLD_OUT = 1;
    public static final long BUY_REPEAT = 2;
    public static final long BUY_NOT_STARTED = 3;
    public static final long BUY_ENDED = 4;

    /** Lua 成功后会立刻发一次 MQ，给它留出时间，避免定时任务马上又发一遍 */
    private static final long FIRST_RETRY_DELAY_MILLIS = 30_000;

    private static final DefaultRedisScript<Long> BUY_SCRIPT = script("lua/seckill_buy.lua");
    private static final DefaultRedisScript<Long> RELEASE_SCRIPT = script("lua/seckill_release.lua");

    /** 回补：key 已过期就不加，否则 HINCRBY 会建出一个只有 stock、没有过期时间的残缺 key */
    private static final DefaultRedisScript<Long> RESTORE_SCRIPT = new DefaultRedisScript<>("""
            if redis.call('EXISTS', KEYS[1]) == 1 then
                return redis.call('HINCRBY', KEYS[1], 'stock', 1)
            end
            return -1
            """, Long.class);

    /** 更新重试信息：消费者可能刚好删掉了这条，存在才写，不把它写回来 */
    private static final DefaultRedisScript<Long> UPDATE_PENDING_SCRIPT = new DefaultRedisScript<>("""
            if redis.call('HEXISTS', KEYS[1], ARGV[1]) == 1 then
                redis.call('HSET', KEYS[1], ARGV[1], ARGV[2])
                return 1
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    private static DefaultRedisScript<Long> script(String path) {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setScriptSource(new ResourceScriptSource(new ClassPathResource(path)));
        script.setResultType(Long.class);
        return script;
    }

    /** 待发消息。retry、nextRetryAt 是定时任务用的 */
    public record PendingRecord(SeckillOrderMsg msg, int retry, long nextRetryAt) {
    }

    // ---------------- 预热 ----------------

    /** 把活动写进 Redis（覆盖）。活动开始前修改商品时也走这里 */
    public void preheat(SeckillGoods goods) {
        String key = RedisKeys.seckillGoods(goods.getId());
        long start = toMillis(goods.getStartTime());
        long end = toMillis(goods.getEndTime());
        redis.opsForHash().putAll(key, Map.of(
                "stock", String.valueOf(goods.getStock()),
                "start", String.valueOf(start),
                "end", String.valueOf(end)));
        redis.expireAt(key, Instant.ofEpochMilli(end).plusSeconds(86400));
    }

    /** 定时任务用：只补缺失的（预热失败、Redis 重启），已有的绝不覆盖，否则库存会被改回去 */
    public void preheatIfAbsent(SeckillGoods goods) {
        if (!Boolean.TRUE.equals(redis.hasKey(RedisKeys.seckillGoods(goods.getId())))) {
            preheat(goods);
            log.info("秒杀商品补预热 id={} stock={}", goods.getId(), goods.getStock());
        }
    }

    public void removeGoods(Long goodsId) {
        redis.delete(RedisKeys.seckillGoods(goodsId));
    }

    // ---------------- 抢购 ----------------

    public long tryBuy(SeckillOrderMsg msg) {
        Long goodsId = msg.getSeckillGoodsId();
        Long userId = msg.getUserId();
        String record = toJson(new PendingRecord(msg, 0, System.currentTimeMillis() + FIRST_RETRY_DELAY_MILLIS));
        Long code = redis.execute(BUY_SCRIPT,
                List.of(RedisKeys.seckillGoods(goodsId), RedisKeys.seckillUsers(goodsId),
                        RedisKeys.SECKILL_PENDING, RedisKeys.seckillFail(goodsId, userId)),
                String.valueOf(userId), String.valueOf(msg.getOrderId()), record);
        return code == null ? -1 : code;
    }

    /** 建单失败且用户没有过错（地址无效、商户打烊）：还名额，允许重抢 */
    public void release(SeckillOrderMsg msg, String reason) {
        Long goodsId = msg.getSeckillGoodsId();
        Long userId = msg.getUserId();
        redis.execute(RELEASE_SCRIPT,
                List.of(RedisKeys.seckillGoods(goodsId), RedisKeys.seckillUsers(goodsId),
                        RedisKeys.SECKILL_PENDING, RedisKeys.seckillFail(goodsId, userId)),
                String.valueOf(userId), String.valueOf(msg.getOrderId()), reason,
                String.valueOf(RedisKeys.SECKILL_FAIL_TTL_SECONDS));
    }

    /**
     * MySQL 已经没库存了（Redis 和 MySQL 对不上，比如 Redis 重启后重新预热）：
     * 只记失败，<b>不还</b> Redis 名额，否则会把一个实际不存在的名额放出去
     */
    public void failWithoutRelease(SeckillOrderMsg msg, String reason) {
        removePending(msg.getOrderId());
        redis.opsForValue().set(RedisKeys.seckillFail(msg.getSeckillGoodsId(), msg.getUserId()), reason,
                java.time.Duration.ofSeconds(RedisKeys.SECKILL_FAIL_TTL_SECONDS));
    }

    /** 订单取消、超时后回补，不从已抢 Set 里删人：一人一单，取消了也不能重抢 */
    public void restoreStock(Long goodsId) {
        redis.execute(RESTORE_SCRIPT, List.of(RedisKeys.seckillGoods(goodsId)));
    }

    // ---------------- 待发消息 ----------------

    public void removePending(Long orderId) {
        redis.opsForHash().delete(RedisKeys.SECKILL_PENDING, String.valueOf(orderId));
    }

    public List<PendingRecord> listPending() {
        return redis.<String, String>opsForHash().values(RedisKeys.SECKILL_PENDING).stream()
                .map(this::parse)
                .toList();
    }

    public void updatePending(PendingRecord record) {
        redis.execute(UPDATE_PENDING_SCRIPT, List.of(RedisKeys.SECKILL_PENDING),
                String.valueOf(record.msg().getOrderId()), toJson(record));
    }

    // ---------------- 查询 ----------------

    /** 查不到（key 已过期）返回 null */
    public Integer remainStock(Long goodsId) {
        Object stock = redis.opsForHash().get(RedisKeys.seckillGoods(goodsId), "stock");
        return stock == null ? null : Integer.valueOf(stock.toString());
    }

    public boolean hasBought(Long goodsId, Long userId) {
        return Boolean.TRUE.equals(redis.opsForSet().isMember(RedisKeys.seckillUsers(goodsId), String.valueOf(userId)));
    }

    public String failReason(Long goodsId, Long userId) {
        return redis.opsForValue().get(RedisKeys.seckillFail(goodsId, userId));
    }

    public static long toMillis(LocalDateTime time) {
        return time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    private PendingRecord parse(String json) {
        try {
            return objectMapper.readValue(json, PendingRecord.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("秒杀待发消息解析失败：" + json, e);
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("序列化失败", e);
        }
    }
}
