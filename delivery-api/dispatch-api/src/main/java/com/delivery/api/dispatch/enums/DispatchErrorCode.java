package com.delivery.api.dispatch.enums;

import com.delivery.common.core.exception.ErrorCode;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * dispatch-service 错误码（50xxx）
 */
@Getter
@AllArgsConstructor
public enum DispatchErrorCode implements ErrorCode {

    ORDER_GRABBED(50001, "订单已被抢"),
    TASK_NOT_FOUND(50002, "派单任务不存在"),
    GRAB_TOO_FREQUENT(50003, "上一单还在处理中，请稍后再试");

    private final Integer code;
    private final String message;
}
