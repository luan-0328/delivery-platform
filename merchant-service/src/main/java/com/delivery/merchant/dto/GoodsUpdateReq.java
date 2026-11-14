package com.delivery.merchant.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 修改商品请求（只更新传了的字段）
 */
@Data
@Schema(description = "修改商品请求（只更新传了的字段）")
public class GoodsUpdateReq {

    @Schema(description = "商品名")
    @Size(max = 30, message = "商品名最多 30 位")
    private String name;

    @Schema(description = "单价")
    @DecimalMin(value = "0.01", message = "单价最低 0.01")
    @DecimalMax(value = "9999.99", message = "单价最高 9999.99")
    @Digits(integer = 4, fraction = 2, message = "单价最多 2 位小数")
    private BigDecimal price;

    /**
     * 改成"现在能卖多少"（比如盘点后货架上还剩 20 件）。不是增量，也不会直接覆盖 MySQL，见接口文档 2.9
     */
    @Schema(description = "库存（现在能卖多少件）", example = "20")
    @Min(value = 0, message = "库存不能小于 0")
    @Max(value = 99999, message = "库存最大 99999")
    private Integer stock;
}
