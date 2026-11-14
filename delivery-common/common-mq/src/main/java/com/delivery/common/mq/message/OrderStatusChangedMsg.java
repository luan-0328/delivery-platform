package com.delivery.common.mq.message;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 订单状态变更广播消息
 */
@Data
@Schema(description = "订单状态变更广播消息")
public class OrderStatusChangedMsg implements Serializable {

    @Schema(description = "订单ID")
    private Long orderId;

    @Schema(description = "原状态")
    private Integer fromStatus;

    @Schema(description = "新状态")
    private Integer toStatus;

    @Schema(description = "下单用户ID")
    private Long userId;

    @Schema(description = "商户ID")
    private Long merchantId;

    @Schema(description = "骑手ID，可为 null")
    private Long riderId;

    @Schema(description = "变更时间")
    private LocalDateTime changeTime;
}
