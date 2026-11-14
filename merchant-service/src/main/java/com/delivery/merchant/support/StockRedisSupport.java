package com.delivery.merchant.support;

import com.delivery.common.mq.message.StockRestoreMsg;
import com.delivery.common.redis.constant.RedisKeys;
import com.delivery.merchant.entity.Goods;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scripting.support.ResourceScriptSource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 商户库存在 Redis 里的部分（开发文档 11.5）。{@code stock:merchant:{merchantId}}，field = goodsId，value = 可售数量。
 * <b>只有 merchant-service 读写这些 key</b>：下单预扣是 TCC，order-service 通过 6.2.3 / 6.2.4 接口调用这里。
 * <pre>
 * Try      {@link #tryDeduct}  扣库存 + 写在途记录 + 状态 T（Lua 原子）
 * Confirm  {@link #confirm}    删在途记录（消费落库扣减消息时，StockDeductListener）
 * Cancel   {@link #cancel}     删在途记录 + 加回库存 + 状态 C（Lua 原子）
 * </pre>
 * <p>
 * 用 StringRedisTemplate：值要是纯数字字符串，Lua 里的 HINCRBY 才能用。
 * RedisTemplate&lt;String, Object&gt; 是 JSON 序列化，存进去的数字会变成带引号的字符串，HINCRBY 直接报错。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StockRedisSupport {

    private static final DefaultRedisScript<Long> RESTORE_SCRIPT = script("lua/stock_restore.lua");
    private static final DefaultRedisScript<Long> SET_SCRIPT = script("lua/stock_set.lua");
    private static final DefaultRedisScript<Long> TRY_SCRIPT = script("lua/stock_try.lua");
    private static final DefaultRedisScript<Long> CANCEL_SCRIPT = script("lua/stock_cancel.lua");

    /** stock_try.lua 的返回值：这笔已经 Cancel 过，拒绝执行（防悬挂） */
    public static final long TRY_REJECTED = -1_000_000L;

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    /** 在途记录：Try 成功、还没 Confirm / Cancel 的预扣。createdAt 给定时任务判断"等了多久" */
    public record Pending(Long orderId, Long merchantId, List<Item> items, long createdAt) {
    }

    public record Item(Long goodsId, Integer quantity) {
    }

    private static DefaultRedisScript<Long> script(String path) {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setScriptSource(new ResourceScriptSource(new ClassPathResource(path)));
        script.setResultType(Long.class);
        return script;
    }

    /** 新增商品：直接写入初始库存 */
    public void put(Long merchantId, Long goodsId, int stock) {
        redis.opsForHash().put(RedisKeys.merchantStock(merchantId), String.valueOf(goodsId), String.valueOf(stock));
    }

    /**
     * 还没加载的商品，用 MySQL 的库存补上；<b>已经有的绝不覆盖</b>（HSETNX）。
     * <p>
     * 已有的值才是准的：MySQL 是异步跟上的，可能还有几笔扣减没落库，用 MySQL 覆盖会把这几笔"吐"回去，造成超卖。
     * 什么时候会缺：上线这套方案之前就存在的商品（第一次下单时加载），以及 Redis 数据丢失。
     */
    public void loadIfAbsent(Long merchantId, Collection<Goods> goodsList) {
        String key = RedisKeys.merchantStock(merchantId);
        for (Goods goods : goodsList) {
            Boolean loaded = redis.opsForHash().putIfAbsent(key, String.valueOf(goods.getId()), String.valueOf(goods.getStock()));
            if (Boolean.TRUE.equals(loaded)) {
                log.info("库存加载进 Redis merchantId={} goodsId={} stock={}", merchantId, goods.getId(), goods.getStock());
            }
        }
    }

    /**
     * 改成新库存，返回修改前的值；还没加载返回 -1
     */
    public long set(Long merchantId, Long goodsId, int stock) {
        Long old = redis.execute(SET_SCRIPT, List.of(RedisKeys.merchantStock(merchantId)),
                String.valueOf(goodsId), String.valueOf(stock));
        return old == null ? -1 : old;
    }

    /** 加减库存（商户改库存的数据库事务回滚时，把 Redis 改回去） */
    public void incr(Long merchantId, Long goodsId, long delta) {
        redis.opsForHash().increment(RedisKeys.merchantStock(merchantId), String.valueOf(goodsId), delta);
    }

    /**
     * 订单取消后回补 Redis，同一订单只加一次
     *
     * @return true 这次加了；false 之前已经加过
     */
    public boolean restore(Long orderId, Long merchantId, List<StockRestoreMsg.Item> items) {
        List<String> args = new ArrayList<>(1 + items.size() * 2);
        args.add(String.valueOf(RedisKeys.STOCK_RESTORED_TTL_SECONDS));
        for (StockRestoreMsg.Item item : items) {
            args.add(String.valueOf(item.getGoodsId()));
            args.add(String.valueOf(item.getQuantity()));
        }
        Long result = redis.execute(RESTORE_SCRIPT,
                List.of(RedisKeys.merchantStock(merchantId), RedisKeys.stockRestored(orderId)), args.toArray());
        return result != null && result == 1;
    }

    // ======================== TCC：下单预扣 ========================

    /**
     * Try：所有商品都够才一起扣，同时写在途记录和状态 T
     *
     * @return 0 成功（重复 Try 也是 0）；i &gt; 0 第 i 个商品不够；i &lt; 0 第 -i 个没加载；{@link #TRY_REJECTED} 已 Cancel（见 stock_try.lua）
     */
    public long tryDeduct(Long orderId, Long merchantId, List<Item> items) {
        Pending pending = new Pending(orderId, merchantId, items, System.currentTimeMillis());
        List<String> args = new ArrayList<>(3 + items.size() * 2);
        args.add(String.valueOf(orderId));
        args.add(toJson(pending));
        args.add(String.valueOf(RedisKeys.STOCK_TX_TTL_SECONDS));
        addItemArgs(args, items);
        Long code = redis.execute(TRY_SCRIPT,
                List.of(RedisKeys.merchantStock(merchantId), RedisKeys.STOCK_PENDING, RedisKeys.stockTx(orderId)),
                args.toArray());
        return code == null ? Long.MIN_VALUE : code;
    }

    /**
     * Cancel：把 Try 扣的还回去
     *
     * @return 1 这次还了；0 不用还（重复 Cancel / 空回滚）；-1 已经 Confirm 过，不能还（见 stock_cancel.lua）
     */
    public long cancel(Long orderId, Long merchantId, List<Item> items) {
        List<String> args = new ArrayList<>(2 + items.size() * 2);
        args.add(String.valueOf(orderId));
        args.add(String.valueOf(RedisKeys.STOCK_TX_TTL_SECONDS));
        addItemArgs(args, items);
        Long result = redis.execute(CANCEL_SCRIPT,
                List.of(RedisKeys.merchantStock(merchantId), RedisKeys.STOCK_PENDING, RedisKeys.stockTx(orderId)),
                args.toArray());
        return result == null ? 0 : result;
    }

    /**
     * Confirm：订单确实建成了（落库扣减消息到了，或者定时任务查到订单存在），删掉在途记录。
     * 状态 T 留着：之后同一个订单的 Try 再来还是幂等返回成功，Cancel 来了会返回 -1。
     */
    public void confirm(Long orderId) {
        redis.opsForHash().delete(RedisKeys.STOCK_PENDING, String.valueOf(orderId));
    }

    /** 定时任务用。在途记录正常只存在几毫秒到几秒（等落库扣减消息），这里几乎是空的，HGETALL 没问题；量大时改成 HSCAN */
    public List<Pending> listPending() {
        List<Pending> list = new ArrayList<>();
        for (Object value : redis.opsForHash().values(RedisKeys.STOCK_PENDING)) {
            try {
                list.add(objectMapper.readValue(value.toString(), Pending.class));
            } catch (JsonProcessingException e) {
                log.error("预扣在途记录解析失败，需要人工处理 value={}", value, e);
            }
        }
        return list;
    }

    private void addItemArgs(List<String> args, List<Item> items) {
        for (Item item : items) {
            args.add(String.valueOf(item.goodsId()));
            args.add(String.valueOf(item.quantity()));
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("序列化失败", e);
        }
    }

    /** 批量读可售库存，没加载的不在返回的 Map 里 */
    public Map<Long, Integer> get(Long merchantId, Collection<Long> goodsIds) {
        Map<Long, Integer> result = new HashMap<>();
        if (goodsIds.isEmpty()) {
            return result;
        }
        List<Long> ids = new ArrayList<>(goodsIds);
        List<Object> fields = new ArrayList<>(ids.size());
        for (Long id : ids) {
            fields.add(String.valueOf(id));
        }
        List<Object> values = redis.opsForHash().multiGet(RedisKeys.merchantStock(merchantId), fields);
        for (int i = 0; i < ids.size(); i++) {
            Object value = values.get(i);
            if (value != null) {
                result.put(ids.get(i), Integer.valueOf(value.toString()));
            }
        }
        return result;
    }
}
