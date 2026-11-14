package com.delivery.api.user.enums;

import com.delivery.common.core.exception.ErrorCode;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * user-service 错误码（10xxx）
 */
@Getter
@AllArgsConstructor
public enum UserErrorCode implements ErrorCode {

    USERNAME_EXISTS(10001, "用户名已存在"),
    LOGIN_FAILED(10002, "用户名或密码错误"),
    ACCOUNT_DISABLED(10003, "账号已被禁用"),
    ADDRESS_NOT_FOUND(10004, "收货地址不存在"),
    ROLE_NOT_ALLOWED(10005, "不允许注册该角色"),
    ADDRESS_LIMIT(10006, "收货地址数量已达上限");

    private final Integer code;
    private final String message;
}
