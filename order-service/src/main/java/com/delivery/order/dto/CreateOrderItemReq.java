package com.delivery.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 下单商品项
 */
@Data
@Schema(description = "下单商品项")
public class CreateOrderItemReq {

    @Schema(description = "商品ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1850000000000000301")
    @NotNull(message = "商品ID不能为空")
    private Long goodsId;

    @Schema(description = "数量 1~99", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    @NotNull(message = "数量不能为空")
    @Min(value = 1, message = "数量至少为 1")
    @Max(value = 99, message = "单个商品最多 99 件")
    private Integer quantity;
}
