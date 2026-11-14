package com.delivery.common.core.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 账号状态
 */
@Getter
@AllArgsConstructor
public enum UserStatus implements CodeEnum {

    DISABLED(0, "禁用"),
    NORMAL(1, "正常");

    private final Integer code;
    private final String desc;
}
