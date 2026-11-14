package com.delivery.api.merchant.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 下单前校验商品后返回的快照
 */
@Data
@Schema(description = "下单前校验商品后返回的快照")
public class GoodsSnapshotDTO implements Serializable {

    @Schema(description = "商品ID")
    private Long goodsId;

    @Schema(description = "商品名")
    private String goodsName;

    @Schema(description = "单价")
    private BigDecimal price;

    @Schema(description = "数量")
    private Integer quantity;
}
