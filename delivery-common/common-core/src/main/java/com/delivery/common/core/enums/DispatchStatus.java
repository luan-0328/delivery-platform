package com.delivery.common.core.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 派单任务状态
 */
@Getter
@AllArgsConstructor
public enum DispatchStatus implements CodeEnum {

    WAITING(10, "等待抢单"),
    GRABBED(20, "已被抢"),
    TIMEOUT(30, "超时未被抢"),
    CANCELLED(90, "已取消");

    private final Integer code;
    private final String desc;
}
