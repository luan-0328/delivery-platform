package com.delivery.merchant.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 修改营业状态请求
 */
@Data
@Schema(description = "修改营业状态请求")
public class BusinessStatusReq {

    @Schema(description = "营业状态：1营业 0打烊", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "营业状态不能为空")
    @Min(value = 0, message = "营业状态只能是 0 或 1")
    @Max(value = 1, message = "营业状态只能是 0 或 1")
    private Integer businessStatus;
}
