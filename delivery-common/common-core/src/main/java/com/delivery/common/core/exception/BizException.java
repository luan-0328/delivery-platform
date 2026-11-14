package com.delivery.common.core.exception;

import lombok.Getter;

/**
 * 业务异常：业务校验不通过时抛出，由全局异常处理转成 Result 返回
 * <pre>
 * throw new BizException(UserErrorCode.USERNAME_EXISTS);
 * throw new BizException(MerchantErrorCode.STOCK_NOT_ENOUGH, "商品库存不足：" + goodsName);
 * </pre>
 */
@Getter
public class BizException extends RuntimeException {

    private final Integer code;

    public BizException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.code = errorCode.getCode();
    }

    /**
     * 自定义提示信息，code 仍用错误码里的
     */
    public BizException(ErrorCode errorCode, String message) {
        super(message);
        this.code = errorCode.getCode();
    }

    /**
     * Feign 调用失败时，把下游返回的 code、message 原样抛出
     */
    public BizException(Integer code, String message) {
        super(message);
        this.code = code;
    }
}
