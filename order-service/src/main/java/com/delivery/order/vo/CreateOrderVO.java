package com.delivery.order.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 创建订单结果
 */
@Data
@Schema(description = "创建订单结果")
public class CreateOrderVO {

    @Schema(description = "订单ID")
    private Long orderId;

    @Schema(description = "订单号")
    private String orderNo;

    @Schema(description = "商品金额")
    private BigDecimal goodsAmount;

    @Schema(description = "配送费")
    private BigDecimal deliveryFee;

    @Schema(description = "订单总额")
    private BigDecimal totalAmount;

    @Schema(description = "支付截止时间")
    private LocalDateTime payExpireTime;
}
