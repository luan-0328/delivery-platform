package com.delivery.api.merchant.enums;

import com.delivery.common.core.exception.ErrorCode;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * merchant-service 错误码（20xxx）
 */
@Getter
@AllArgsConstructor
public enum MerchantErrorCode implements ErrorCode {

    MERCHANT_NOT_FOUND(20001, "商户不存在"),
    MERCHANT_CLOSED(20002, "商户已打烊"),
    GOODS_NOT_FOUND(20003, "商品不存在"),
    GOODS_OFF_SHELF(20004, "商品已下架"),
    STOCK_NOT_ENOUGH(20005, "商品库存不足"),
    MERCHANT_EXISTS(20006, "商户档案已存在"),
    GOODS_NOT_BELONG(20007, "商品不属于该商户");

    private final Integer code;
    private final String message;
}
