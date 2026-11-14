package com.delivery.common.mq.message;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;

/**
 * 订单支付超时检查消息
 */
@Data
@Schema(description = "订单支付超时检查消息")
public class OrderTimeoutMsg implements Serializable {

    @Schema(description = "订单ID")
    private Long orderId;
}
