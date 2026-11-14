package com.delivery.dispatch.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 可抢订单
 */
@Data
@Schema(description = "可抢订单")
public class AvailableTaskVO {

    @Schema(description = "订单ID")
    private Long orderId;

    @Schema(description = "商户名称")
    private String merchantName;

    @Schema(description = "商户地址")
    private String merchantAddress;

    @Schema(description = "商户经度")
    private BigDecimal merchantLng;

    @Schema(description = "商户纬度")
    private BigDecimal merchantLat;

    @Schema(description = "收货地址")
    private String receiverAddress;

    @Schema(description = "收货经度")
    private BigDecimal receiverLng;

    @Schema(description = "收货纬度")
    private BigDecimal receiverLat;

    @Schema(description = "配送费")
    private BigDecimal deliveryFee;

    @Schema(description = "骑手到商户的距离（米）")
    private Integer distanceToMerchant;

    @Schema(description = "派单时间")
    private LocalDateTime createTime;
}
