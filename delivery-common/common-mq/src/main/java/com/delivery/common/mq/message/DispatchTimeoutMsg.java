package com.delivery.common.mq.message;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;

/**
 * 派单超时检查消息
 */
@Data
@Schema(description = "派单超时检查消息")
public class DispatchTimeoutMsg implements Serializable {

    @Schema(description = "派单任务ID")
    private Long taskId;

    @Schema(description = "订单ID")
    private Long orderId;

    @Schema(description = "发送时的派单轮次，与任务当前轮次不一致时丢弃")
    private Integer round;
}
