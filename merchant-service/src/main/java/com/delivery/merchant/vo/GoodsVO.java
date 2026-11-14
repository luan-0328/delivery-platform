package com.delivery.merchant.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 商品信息
 */
@Data
@Schema(description = "商品信息")
public class GoodsVO {

    @Schema(description = "商品ID")
    private Long id;

    @Schema(description = "商户ID")
    private Long merchantId;

    @Schema(description = "商品名")
    private String name;

    @Schema(description = "单价")
    private BigDecimal price;

    @Schema(description = "剩余库存")
    private Integer stock;

    @Schema(description = "状态：1上架 0下架")
    private Integer status;
}
