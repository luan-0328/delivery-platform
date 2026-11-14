package com.delivery.api.rider.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;

/**
 * 附近在线骑手
 */
@Data
@Schema(description = "附近在线骑手")
public class NearbyRiderDTO implements Serializable {

    @Schema(description = "骑手ID")
    private Long riderId;

    @Schema(description = "到中心点的距离（米）")
    private Integer distance;
}
