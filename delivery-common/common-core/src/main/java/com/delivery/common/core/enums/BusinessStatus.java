package com.delivery.common.core.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 商户营业状态
 */
@Getter
@AllArgsConstructor
public enum BusinessStatus implements CodeEnum {

    CLOSED(0, "打烊"),
    OPEN(1, "营业");

    private final Integer code;
    private final String desc;
}
