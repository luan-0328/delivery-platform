package com.delivery.common.mq.message;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;

/**
 * 派单失败消息：超过最大轮数仍然没有骑手接单，通知 order-service 取消订单并退款
 */
@Data
@Schema(description = "派单失败消息")
public class DispatchFailedMsg implements Serializable {

    @Schema(description = "订单ID")
    private Long orderId;
}
