package com.delivery.common.core.result;

import com.delivery.common.core.exception.BizException;
import com.delivery.common.core.exception.ErrorCode;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 统一响应
 * <p>
 * 所有接口（包括 Feign 内部接口）都返回 Result。HTTP 状态码统一 200，业务成功与否看 code。
 *
 * @param <T> data 的类型；用泛型而不是直接写 Object，Swagger 能展示 data 的具体结构，Feign 调用方也能直接拿到类型
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "统一响应")
public class Result<T> implements Serializable {

    public static final int SUCCESS_CODE = 0;
    public static final String SUCCESS_MESSAGE = "success";

    @Schema(description = "状态码：0 成功，其他见错误码表", example = "0")
    private Integer code;

    @Schema(description = "提示信息", example = "success")
    private String message;

    @Schema(description = "业务数据")
    private T data;

    public static <T> Result<T> ok() {
        return new Result<>(SUCCESS_CODE, SUCCESS_MESSAGE, null);
    }

    public static <T> Result<T> ok(T data) {
        return new Result<>(SUCCESS_CODE, SUCCESS_MESSAGE, data);
    }

    public static <T> Result<T> fail(Integer code, String message) {
        return new Result<>(code, message, null);
    }

    public static <T> Result<T> fail(ErrorCode errorCode) {
        return new Result<>(errorCode.getCode(), errorCode.getMessage(), null);
    }

    /**
     * Feign 调用方判断用；加 @JsonIgnore 避免序列化出 success 字段
     */
    @JsonIgnore
    public boolean isSuccess() {
        return code != null && code == SUCCESS_CODE;
    }

    /**
     * Feign 调用方取数据：成功返回 data，失败把下游的 code、message 原样抛成 BizException
     * <pre>
     * MerchantBriefDTO merchant = merchantClient.check(merchantId).unwrap();
     * </pre>
     * 在 @Transactional 方法里，这样抛出去会让本地事务回滚。
     */
    public T unwrap() {
        if (!isSuccess()) {
            throw new BizException(code, message);
        }
        return data;
    }
}
