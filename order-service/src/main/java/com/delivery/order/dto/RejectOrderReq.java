package com.delivery.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 商户拒单请求
 */
@Data
@Schema(description = "商户拒单请求")
public class RejectOrderReq {

    @Schema(description = "拒单原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "原料售罄")
    @NotBlank(message = "拒单原因不能为空")
    @Size(max = 100, message = "拒单原因最多 100 位")
    private String reason;
}
