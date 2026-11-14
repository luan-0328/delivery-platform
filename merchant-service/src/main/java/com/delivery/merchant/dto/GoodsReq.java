package com.delivery.merchant.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 新增商品请求
 */
@Data
@Schema(description = "新增商品请求")
public class GoodsReq {

    @Schema(description = "商品名", requiredMode = Schema.RequiredMode.REQUIRED, example = "鲜牛奶")
    @NotBlank(message = "商品名不能为空")
    @Size(max = 30, message = "商品名最多 30 位")
    private String name;

    @Schema(description = "单价", requiredMode = Schema.RequiredMode.REQUIRED, example = "15.00")
    @NotNull(message = "单价不能为空")
    @DecimalMin(value = "0.01", message = "单价最低 0.01")
    @DecimalMax(value = "9999.99", message = "单价最高 9999.99")
    @Digits(integer = 4, fraction = 2, message = "单价最多 2 位小数")
    private BigDecimal price;

    @Schema(description = "库存", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    @NotNull(message = "库存不能为空")
    @Min(value = 0, message = "库存不能小于 0")
    @Max(value = 99999, message = "库存最大 99999")
    private Integer stock;

    @Schema(description = "状态：1上架 0下架，默认 1")
    @Min(value = 0, message = "状态只能是 0 或 1")
    @Max(value = 1, message = "状态只能是 0 或 1")
    private Integer status;
}
