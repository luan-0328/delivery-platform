package com.delivery.order.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 订单状态流水
 */
@Data
@Schema(description = "订单状态流水")
public class OrderStatusLogVO {

    @Schema(description = "原状态，创建时为 null")
    private Integer fromStatus;

    @Schema(description = "新状态")
    private Integer toStatus;

    @Schema(description = "新状态描述")
    private String toStatusDesc;

    @Schema(description = "操作人角色：USER/MERCHANT/RIDER/SYSTEM")
    private String operatorRole;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "时间")
    private LocalDateTime createTime;
}
