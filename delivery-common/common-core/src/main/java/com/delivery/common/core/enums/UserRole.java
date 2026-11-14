package com.delivery.common.core.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 用户角色，以字符串（枚举名）存库、放进 JWT 和请求头
 */
@Getter
@AllArgsConstructor
public enum UserRole {

    USER("用户"),
    MERCHANT("商户"),
    RIDER("骑手"),
    ADMIN("管理员");

    private final String desc;

    /**
     * 按名称解析，非法值返回 null
     */
    public static UserRole of(String name) {
        if (name == null) {
            return null;
        }
        for (UserRole r : values()) {
            if (r.name().equals(name)) {
                return r;
            }
        }
        return null;
    }
}
