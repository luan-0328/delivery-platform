package com.delivery.rider.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 骑手信息
 */
@Data
@Schema(description = "骑手信息")
public class RiderVO {

    @Schema(description = "骑手ID")
    private Long id;

    @Schema(description = "真实姓名")
    private String realName;

    @Schema(description = "手机号")
    private String phone;

    @Schema(description = "工作状态：0离线 1在线")
    private Integer workStatus;

    @Schema(description = "工作状态描述")
    private String workStatusDesc;

    @Schema(description = "最新经度，离线为 null")
    private BigDecimal lng;

    @Schema(description = "最新纬度，离线为 null")
    private BigDecimal lat;

    @Schema(description = "最近一次位置上报时间")
    private LocalDateTime lastReportTime;
}
