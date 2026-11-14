package com.delivery.order.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 订单列表项
 */
@Data
@Schema(description = "订单列表项")
public class OrderListVO {

    @Schema(description = "订单ID")
    private Long orderId;

    @Schema(description = "订单号")
    private String orderNo;

    @Schema(description = "订单状态")
    private Integer status;

    @Schema(description = "订单状态描述")
    private String statusDesc;

    @Schema(description = "商户ID")
    private Long merchantId;

    @Schema(description = "商户名称")
    private String merchantName;

    @Schema(description = "订单总额")
    private BigDecimal totalAmount;

    @Schema(description = "商品摘要", example = "鲜牛奶 x2 等 3 件")
    private String itemSummary;

    @Schema(description = "下单时间")
    private LocalDateTime createTime;
}
