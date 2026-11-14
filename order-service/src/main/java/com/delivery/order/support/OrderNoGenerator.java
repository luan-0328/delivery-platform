package com.delivery.order.support;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * 业务单号：yyyyMMdd + 雪花 id（接口文档 3.1）
 * <p>
 * 以前是"yyyyMMddHHmmss + 6 位随机数"，同一秒内的单号只靠 100 万个随机数区分。按生日问题估算，
 * 同一秒 n 单至少撞一次的概率约 n²/(2×10⁶)：每秒 100 单约 0.5%（几分钟就撞一次），每秒 1000 单接近 40%，
 * 撞上就是 uk_order_no 的 DuplicateKeyException，下单失败。
 * <p>
 * 现在单号直接带上主键的雪花 id：雪花 id 本身全局唯一，单号也就唯一，不用再靠唯一键兜底。
 * 日期前缀只是给人看（客服、对账按天查），长度 8 + 19 = 27 位，t_order.order_no 是 VARCHAR(32) 放得下。
 * <p>
 * 前提：多个实例的雪花 workerId 不重复。MyBatis-Plus 默认按 MAC + 进程号算 workerId，机器少时基本不会撞；
 * 实例多了要显式配置（比如启动时从 Redis 领一个 workerId）。
 */
public final class OrderNoGenerator {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd");

    private OrderNoGenerator() {
    }

    /** 订单号，传订单的雪花 id，如 202611111988237451234567890 */
    public static String orderNo(long orderId) {
        return LocalDate.now().format(FORMATTER) + orderId;
    }

    /** 支付流水号，P 开头，传支付记录的雪花 id，如 P202611111988237451234567891 */
    public static String payNo(long paymentId) {
        return "P" + LocalDate.now().format(FORMATTER) + paymentId;
    }
}
