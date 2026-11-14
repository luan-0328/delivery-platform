package com.delivery.common.core.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 支付流水状态（t_payment.status）
 */
@Getter
@AllArgsConstructor
public enum PaymentStatus implements CodeEnum {

    PAID(1, "已支付"),
    REFUNDED(2, "已退款");

    private final Integer code;
    private final String desc;
}
