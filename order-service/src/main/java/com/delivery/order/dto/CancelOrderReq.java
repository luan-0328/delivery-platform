package com.delivery.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 用户取消订单请求
 */
@Data
@Schema(description = "用户取消订单请求")
public class CancelOrderReq {

    @Schema(description = "取消原因（可选）")
    @Size(max = 100, message = "取消原因最多 100 位")
    private String reason;
}
