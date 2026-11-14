package com.delivery.order.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 订单商品
 */
@Data
@Schema(description = "订单商品")
public class OrderItemVO {

    @Schema(description = "商品ID")
    private Long goodsId;

    @Schema(description = "商品名")
    private String goodsName;

    @Schema(description = "单价")
    private BigDecimal price;

    @Schema(description = "数量")
    private Integer quantity;

    @Schema(description = "小计 = 单价 × 数量")
    private BigDecimal amount;
}
