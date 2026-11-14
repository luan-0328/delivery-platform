package com.delivery.order.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 支付结果
 */
@Data
@Schema(description = "支付结果")
public class PayVO {

    @Schema(description = "订单ID")
    private Long orderId;

    @Schema(description = "支付流水号")
    private String payNo;

    @Schema(description = "支付金额")
    private BigDecimal payAmount;

    @Schema(description = "支付时间")
    private LocalDateTime payTime;
}
