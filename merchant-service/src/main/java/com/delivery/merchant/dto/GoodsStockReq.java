package com.delivery.merchant.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 修改库存请求：改成"现在能卖多少"
 */
@Data
@Schema(description = "修改库存请求：改成现在能卖多少")
public class GoodsStockReq {

    @Schema(description = "库存", requiredMode = Schema.RequiredMode.REQUIRED, example = "20")
    @NotNull(message = "库存不能为空")
    @Min(value = 0, message = "库存不能小于 0")
    @Max(value = 99999, message = "库存最大 99999")
    private Integer stock;
}
