package com.delivery.common.core.exception;

/**
 * 错误码接口，各模块的错误码枚举实现它
 * <p>
 * 号段：通用 400~503；user 10xxx；merchant 20xxx；order 30xxx；rider 40xxx；dispatch 50xxx
 */
public interface ErrorCode {

    Integer getCode();

    String getMessage();
}
