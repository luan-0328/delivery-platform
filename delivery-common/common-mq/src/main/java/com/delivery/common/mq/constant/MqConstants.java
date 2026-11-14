package com.delivery.common.mq.constant;

/**
 * RabbitMQ 交换机、队列、路由键（开发文档 12.1）
 * <p>
 * 队列由消费方声明（各服务 config 包下的 XxxMqConfig），生产方只需要交换机 + 路由键。
 */
public final class MqConstants {

    private MqConstants() {
    }

    // ---------------- 订单支付超时（TTL + 死信） ----------------

    /** 延迟交换机：下单后发到这里 */
    public static final String ORDER_DELAY_EXCHANGE = "order.delay.exchange";
    public static final String ORDER_DELAY_KEY = "order.delay";
    /** 延迟队列：没有消费者，消息到期后转入死信交换机 */
    public static final String ORDER_DELAY_QUEUE = "order.delay.queue";

    public static final String ORDER_DLX_EXCHANGE = "order.dlx.exchange";
    public static final String ORDER_TIMEOUT_KEY = "order.timeout";
    /** order-service 消费：检查并取消未支付订单 */
    public static final String ORDER_TIMEOUT_QUEUE = "order.timeout.queue";

    // ---------------- 订单事件（topic） ----------------

    public static final String ORDER_EVENT_EXCHANGE = "order.event.exchange";
    /** 商户接单 → 派单 */
    public static final String ORDER_ACCEPTED_KEY = "order.accepted";
    /** 订单状态变更广播（多单模式下暂时没有订阅方，order-service 暂不发送，接口文档 7.3） */
    public static final String ORDER_STATUS_CHANGED_KEY = "order.status.changed";

    /** dispatch-service 消费：商户已接单，开始派单 */
    public static final String DISPATCH_ORDER_ACCEPTED_QUEUE = "dispatch.order.accepted.queue";

    /** 订单取消 / 拒单 / 超时 → 回补库存（本地消息表发出，最终一致） */
    public static final String ORDER_STOCK_RESTORE_KEY = "order.stock.restore";

    /** merchant-service 消费：回补库存 */
    public static final String MERCHANT_STOCK_RESTORE_QUEUE = "merchant.stock.restore.queue";

    /** 下单成功 → 数据库扣库存（Redis 已经预扣，这里只是把扣减落到 MySQL，本地消息表发出） */
    public static final String ORDER_STOCK_DEDUCT_KEY = "order.stock.deduct";

    /** merchant-service 消费：数据库扣库存 + 写扣减流水 */
    public static final String MERCHANT_STOCK_DEDUCT_QUEUE = "merchant.stock.deduct.queue";

    // ---------------- 商户事件（topic） ----------------

    public static final String MERCHANT_EVENT_EXCHANGE = "merchant.event.exchange";
    /** 数据库扣库存时发现实际库存不够（Redis 和 MySQL 对不上） */
    public static final String STOCK_SHORTAGE_KEY = "merchant.stock.shortage";
    /** order-service 消费：缺货自动取消、退款 */
    public static final String ORDER_STOCK_SHORTAGE_QUEUE = "order.stock.shortage.queue";

    // ---------------- 派单超时（TTL + 死信） ----------------

    public static final String DISPATCH_DELAY_EXCHANGE = "dispatch.delay.exchange";
    public static final String DISPATCH_DELAY_KEY = "dispatch.delay";
    public static final String DISPATCH_DELAY_QUEUE = "dispatch.delay.queue";

    public static final String DISPATCH_DLX_EXCHANGE = "dispatch.dlx.exchange";
    public static final String DISPATCH_TIMEOUT_KEY = "dispatch.timeout";
    /** dispatch-service 消费：派单超时，扩大范围重派 */
    public static final String DISPATCH_TIMEOUT_QUEUE = "dispatch.timeout.queue";

    // ---------------- 派单事件（topic） ----------------

    public static final String DISPATCH_EVENT_EXCHANGE = "dispatch.event.exchange";
    /** 超过最大轮数仍然没有骑手接单（dispatch-service 的本地消息表发出） */
    public static final String DISPATCH_FAILED_KEY = "dispatch.failed";
    /** order-service 消费：取消订单、退款、回补库存 */
    public static final String ORDER_DISPATCH_FAILED_QUEUE = "order.dispatch.failed.queue";

    // ---------------- 秒杀（削峰：Redis 扣完库存后发到这里，消费者按自己的速度建单） ----------------

    public static final String SECKILL_EXCHANGE = "seckill.exchange";
    public static final String SECKILL_ORDER_KEY = "seckill.order";
    /** order-service 消费：扣 MySQL 库存 + 建订单 */
    public static final String SECKILL_ORDER_QUEUE = "seckill.order.queue";

    // ---------------- 消费失败兜底 ----------------

    /** 业务队列 nack 后进入这里，路由键 = 原队列名，队列名 = 原队列名 + ".error" */
    public static final String ERROR_DLX_EXCHANGE = "error.dlx.exchange";

    public static String errorQueue(String queue) {
        return queue + ".error";
    }
}
