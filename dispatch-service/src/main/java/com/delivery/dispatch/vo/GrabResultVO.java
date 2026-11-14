package com.delivery.dispatch.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 抢单结果
 */
@Data
@Schema(description = "抢单结果")
public class GrabResultVO {

    @Schema(description = "订单ID")
    private Long orderId;

    @Schema(description = "骑手ID")
    private Long riderId;

    @Schema(description = "抢单时间")
    private LocalDateTime grabTime;
}
