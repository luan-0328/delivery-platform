package com.delivery.common.redis.constant;

import com.delivery.common.core.constant.AuthConstants;

/**
 * Redis Key 统一定义，业务代码里不要手拼 Key（开发文档 11.1）
 */
public final class RedisKeys {

    private RedisKeys() {
    }

    // ---------------- 骑手 ----------------

    /** 在线骑手位置 GEO，member = riderId */
    public static final String RIDER_GEO = "rider:geo";

    /** 骑手心跳，60 秒没上报视为离线 */
    public static final long RIDER_ACTIVE_TTL_SECONDS = 60;

    public static String riderActive(Long riderId) {
        return "rider:location:active:" + riderId;
    }

    // ---------------- 商户 ----------------

    /** 商户缓存 TTL 30 分钟 + 随机 0~5 分钟（防雪崩） */
    public static final long MERCHANT_INFO_TTL_MINUTES = 30;
    public static final long MERCHANT_NULL_TTL_MINUTES = 2;

    public static String merchantInfo(Long merchantId) {
        return "merchant:info:" + merchantId;
    }

    /** 空值缓存，防穿透 */
    public static String merchantNull(Long merchantId) {
        return "merchant:info:null:" + merchantId;
    }

    public static String merchantRebuildLock(Long merchantId) {
        return "lock:merchant:rebuild:" + merchantId;
    }

    /**
     * 商户上架商品列表 TTL 5 分钟 + 随机 0~60 秒。
     * 比商户详情短：下单扣库存不删这个缓存，列表上的库存允许有几分钟延迟，TTL 短一点让它尽快刷新
     */
    public static final long MERCHANT_GOODS_TTL_MINUTES = 5;
    public static final long MERCHANT_GOODS_TTL_RANDOM_SECONDS = 60;

    /** 用户浏览的商户商品列表（接口文档 2.7），value = List&lt;GoodsVO&gt; */
    public static String merchantGoods(Long merchantId) {
        return "merchant:goods:" + merchantId;
    }

    public static String merchantGoodsRebuildLock(Long merchantId) {
        return "lock:merchant:goods:rebuild:" + merchantId;
    }

    // ---------------- 库存（Redis 预扣，开发文档 11.5） ----------------

    /**
     * 商户的可售库存 Hash：field = goodsId，value = 可售数量。<b>以它为准</b>，MySQL 的 t_goods.stock 异步跟上。
     * <ul>
     *     <li>只有 merchant-service 读写（2026-11-11 起，下单预扣也改成 merchant 的 TCC 接口，order-service 不再碰这个 key）；</li>
     *     <li>不设过期时间：过期后重新从 MySQL 加载会丢掉还没落库的扣减；</li>
     *     <li>按商户分 key：一个订单只有一个商户的商品，扣减只碰一个商户的 key。</li>
     * </ul>
     */
    public static String merchantStock(Long merchantId) {
        return "stock:merchant:" + merchantId;
    }

    /**
     * 预扣在途 Hash（TCC 里"Try 了、还没 Confirm / Cancel"的记录）：field = orderId，value = 预扣明细 JSON。
     * Try 的 Lua 和扣库存原子写入；落库扣减消息消费时删除（Confirm）；Cancel 时删除并加回库存。
     * 两者都没等到（调用方挂了、消息还没到），merchant-service 的定时任务问 order-service 订单在不在来补。
     */
    public static final String STOCK_PENDING = "stock:pending";

    /** 预扣事务状态保留 24 小时：比任何一个迟到的 Try 请求都久得多 */
    public static final long STOCK_TX_TTL_SECONDS = 24 * 3600;

    /**
     * 一笔预扣（一个订单）的 TCC 状态：T = Try 过，C = Cancel 过。
     * <ul>
     *     <li>幂等：同一个订单的 Try 再来一次，看到 T 直接返回成功，不会扣两次；</li>
     *     <li>防悬挂：Cancel 先到（Try 请求在网络里耽搁了、调用方已经超时放弃）会写 C，Try 晚到时看到 C 拒绝执行。</li>
     * </ul>
     */
    public static String stockTx(Long orderId) {
        return "stock:tx:" + orderId;
    }

    /** 回补标记保留 7 天：同一订单的回补消息在这期间重复投递，Redis 只加一次 */
    public static final long STOCK_RESTORED_TTL_SECONDS = 7 * 24 * 3600;

    public static String stockRestored(Long orderId) {
        return "stock:restored:" + orderId;
    }

    // ---------------- 订单 ----------------

    public static final long ORDER_DETAIL_TTL_MINUTES = 10;

    /** 订单详情缓存（状态变更时删除） */
    public static String orderDetail(Long orderId) {
        return "order:status:" + orderId;
    }

    /** 防重复下单，TTL 10 秒 */
    public static final long ORDER_SUBMIT_TTL_SECONDS = 10;

    public static String orderSubmit(Long userId, String requestId) {
        return "order:submit:" + userId + ":" + requestId;
    }

    // ---------------- 秒杀 ----------------

    /** 待发消息 Hash（Redis 版的本地消息表），field = orderId，Lua 里和扣库存原子写入，建单完成后删除 */
    public static final String SECKILL_PENDING = "seckill:pending";

    /** 抢购失败原因的保留时间 */
    public static final long SECKILL_FAIL_TTL_SECONDS = 3600;

    /** 秒杀商品 Hash：stock 剩余库存、start / end 活动起止毫秒 */
    public static String seckillGoods(Long seckillGoodsId) {
        return "seckill:goods:" + seckillGoodsId;
    }

    /** 已抢用户 Set，一人一单的第一道防线 */
    public static String seckillUsers(Long seckillGoodsId) {
        return "seckill:users:" + seckillGoodsId;
    }

    /** 抢购失败原因（地址无效、商户打烊），供前端轮询 */
    public static String seckillFail(Long seckillGoodsId, Long userId) {
        return "seckill:fail:" + seckillGoodsId + ":" + userId;
    }

    // ---------------- 调度 ----------------

    /** 抢单锁（Redisson），按订单：同一个订单只能被一个骑手抢到 */
    public static String grabLock(Long orderId) {
        return "lock:grab:" + orderId;
    }

    /**
     * 抢单锁（Redisson），按骑手：同一个骑手的抢单请求排队执行（多单模式下要先数手上几单再分配，接口文档 5.2）。
     * 和 grabLock 同时用时，<b>固定先拿骑手锁、再拿订单锁</b>，所有请求加锁顺序一致，不会互相等待造成死锁
     */
    public static String grabRiderLock(Long riderId) {
        return "lock:grab:rider:" + riderId;
    }

    // ---------------- 鉴权 ----------------

    /** 退出登录的 token 黑名单，value 随便存（"1"），TTL = token 剩余有效期 */
    public static String tokenBlack(String jti) {
        return AuthConstants.TOKEN_BLACK_PREFIX + jti;
    }
}
