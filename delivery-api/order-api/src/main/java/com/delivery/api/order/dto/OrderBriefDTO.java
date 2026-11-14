package com.delivery.api.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;

/**
 * 订单简要信息
 */
@Data
@Schema(description = "订单简要信息")
public class OrderBriefDTO implements Serializable {

    @Schema(description = "订单ID")
    private Long orderId;

    @Schema(description = "订单状态")
    private Integer status;

    @Schema(description = "下单用户ID")
    private Long userId;

    @Schema(description = "商户ID")
    private Long merchantId;

    @Schema(description = "骑手ID")
    private Long riderId;
}
