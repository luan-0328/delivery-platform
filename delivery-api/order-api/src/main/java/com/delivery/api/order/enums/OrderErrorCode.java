package com.delivery.api.order.enums;

import com.delivery.common.core.exception.ErrorCode;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * order-service 错误码（30xxx）
 */
@Getter
@AllArgsConstructor
public enum OrderErrorCode implements ErrorCode {

    ORDER_NOT_FOUND(30001, "订单不存在"),
    ORDER_STATUS_CHANGED(30002, "订单状态已变更，请刷新后重试"),
    ORDER_NO_PERMISSION(30003, "无权操作该订单"),
    REPEAT_SUBMIT(30004, "请勿重复提交"),
    ORDER_PAY_TIMEOUT(30005, "订单已超时取消"),
    RIDER_ORDER_FULL(30006, "手上订单已达上限，送完再来抢"),
    SECKILL_NOT_FOUND(30007, "秒杀商品不存在"),
    SECKILL_NOT_STARTED(30008, "秒杀还没开始"),
    SECKILL_ENDED(30009, "秒杀已结束"),
    SECKILL_SOLD_OUT(30010, "已经抢光了"),
    SECKILL_REPEAT(30011, "每人限抢一件"),
    SECKILL_LOCKED(30012, "活动已开始，不能修改或删除"),
    SECKILL_TIME_INVALID(30013, "活动时间不合法：开始时间要晚于现在，结束时间要晚于开始时间"),
    SECKILL_PRICE_INVALID(30014, "秒杀价不能高于原价");

    private final Integer code;
    private final String message;
}
