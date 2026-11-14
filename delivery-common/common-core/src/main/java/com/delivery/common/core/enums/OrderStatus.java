package com.delivery.common.core.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.EnumSet;
import java.util.Set;

/**
 * 订单状态，流转规则见开发文档第 6 章
 * <pre>
 * WAIT_PAY ─支付→ WAIT_MERCHANT_ACCEPT ─接单→ WAIT_RIDER ─抢单→ RIDER_ACCEPTED ─取货→ DELIVERING ─送达→ COMPLETED
 *    └─超时/取消→ CANCELLED      └─拒单/取消→ CANCELLED        └─派单失败→ CANCELLED
 * </pre>
 */
@Getter
@AllArgsConstructor
public enum OrderStatus implements CodeEnum {

    WAIT_PAY(10, "待支付"),
    WAIT_MERCHANT_ACCEPT(20, "待商户接单"),
    WAIT_RIDER(30, "待骑手接单"),
    RIDER_ACCEPTED(40, "骑手已接单"),
    DELIVERING(50, "配送中"),
    COMPLETED(60, "已完成"),
    CANCELLED(90, "已取消");

    private final Integer code;
    private final String desc;

    /**
     * 当前状态能否流转到目标状态。注意这只是规则校验，并发安全靠 SQL 条件更新（WHERE status = 当前状态）
     */
    public boolean canTransferTo(OrderStatus target) {
        return nextStatuses().contains(target);
    }

    public Set<OrderStatus> nextStatuses() {
        return switch (this) {
            case WAIT_PAY -> EnumSet.of(WAIT_MERCHANT_ACCEPT, CANCELLED);
            case WAIT_MERCHANT_ACCEPT -> EnumSet.of(WAIT_RIDER, CANCELLED);
            case WAIT_RIDER -> EnumSet.of(RIDER_ACCEPTED, CANCELLED);
            case RIDER_ACCEPTED -> EnumSet.of(DELIVERING);
            case DELIVERING -> EnumSet.of(COMPLETED);
            case COMPLETED, CANCELLED -> EnumSet.noneOf(OrderStatus.class);
        };
    }

    public static OrderStatus of(Integer code) {
        return CodeEnum.of(OrderStatus.class, code);
    }
}
