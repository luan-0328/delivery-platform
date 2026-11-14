package com.delivery.api.rider.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;

/**
 * 骑手简要信息
 */
@Data
@Schema(description = "骑手简要信息")
public class RiderBriefDTO implements Serializable {

    @Schema(description = "骑手ID")
    private Long riderId;

    @Schema(description = "骑手账号ID")
    private Long userId;

    @Schema(description = "真实姓名")
    private String realName;

    @Schema(description = "手机号")
    private String phone;

    @Schema(description = "工作状态：0离线 1在线")
    private Integer workStatus;
}
