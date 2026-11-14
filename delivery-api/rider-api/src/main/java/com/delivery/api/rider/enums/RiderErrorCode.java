package com.delivery.api.rider.enums;

import com.delivery.common.core.exception.ErrorCode;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * rider-service 错误码（40xxx）
 */
@Getter
@AllArgsConstructor
public enum RiderErrorCode implements ErrorCode {

    RIDER_NOT_FOUND(40001, "骑手不存在"),
    RIDER_EXISTS(40002, "骑手档案已存在"),
    RIDER_OFFLINE(40003, "骑手未上线");

    private final Integer code;
    private final String message;
}
