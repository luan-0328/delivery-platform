package com.delivery.common.mq.message;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 商户已接单消息（触发派单）
 */
@Data
@Schema(description = "商户已接单消息（触发派单）")
public class OrderAcceptedMsg implements Serializable {

    @Schema(description = "订单ID")
    private Long orderId;

    @Schema(description = "商户ID")
    private Long merchantId;

    @Schema(description = "商户名称")
    private String merchantName;

    @Schema(description = "商户地址")
    private String merchantAddress;

    @Schema(description = "商户经度（派单中心点）")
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
}
