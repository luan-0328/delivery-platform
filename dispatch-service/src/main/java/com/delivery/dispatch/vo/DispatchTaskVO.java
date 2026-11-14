package com.delivery.dispatch.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 派单任务详情
 */
@Data
@Schema(description = "派单任务详情")
public class DispatchTaskVO {

    @Schema(description = "派单任务ID")
    private Long taskId;

    @Schema(description = "订单ID")
    private Long orderId;

    @Schema(description = "派单状态：10等待抢单 20已被抢 30超时 90取消")
    private Integer status;

    @Schema(description = "派单状态描述")
    private String statusDesc;

    @Schema(description = "抢到的骑手ID")
    private Long riderId;

    @Schema(description = "当前搜索半径（米）")
    private Integer radius;

    @Schema(description = "第几轮")
    private Integer round;

    @Schema(description = "本轮推送的骑手ID")
    private List<Long> notifiedRiderIds;

    @Schema(description = "抢单时间")
    private LocalDateTime grabTime;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
