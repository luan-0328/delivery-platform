package com.delivery.common.core.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 骑手工作状态（多单模式）
 * <p>
 * 只有在线 / 离线。骑手手上有几单不记在骑手身上，由 order-service 按订单表统计
 * （rider_id = ? AND status IN (40, 50)），抢单时判断是否达到上限（接口文档 4.0）。
 */
@Getter
@AllArgsConstructor
public enum RiderWorkStatus implements CodeEnum {

    OFFLINE(0, "离线"),
    ONLINE(1, "在线");

    private final Integer code;
    private final String desc;
}
