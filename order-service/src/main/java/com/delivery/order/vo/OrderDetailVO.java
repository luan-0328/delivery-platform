package com.delivery.order.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 订单详情
 */
@Data
@Schema(description = "订单详情")
public class OrderDetailVO {

    @Schema(description = "订单ID")
    private Long orderId;

    @Schema(description = "订单号")
    private String orderNo;

    @Schema(description = "订单状态")
    private Integer status;

    @Schema(description = "订单状态描述")
    private String statusDesc;

    @Schema(description = "支付状态：0未支付 1已支付 2已退款")
    private Integer payStatus;

    @Schema(description = "下单用户ID")
    private Long userId;

    @Schema(description = "商户ID")
    private Long merchantId;

    @Schema(description = "商户名称")
    private String merchantName;

    @Schema(description = "商户地址")
    private String merchantAddress;

    @Schema(description = "骑手ID，未分配为 null")
    private Long riderId;

    @Schema(description = "商品金额")
    private BigDecimal goodsAmount;

    @Schema(description = "配送费")
    private BigDecimal deliveryFee;

    @Schema(description = "订单总额")
    private BigDecimal totalAmount;

    @Schema(description = "收货人")
    private String receiverName;

    @Schema(description = "收货电话（商户、骑手看到的是脱敏号码）")
    private String receiverPhone;

    @Schema(description = "收货地址")
    private String receiverAddress;

    @Schema(description = "收货经度")
    private BigDecimal receiverLng;

    @Schema(description = "收货纬度")
    private BigDecimal receiverLat;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "取消原因：PAY_TIMEOUT/USER_CANCEL/MERCHANT_REJECT")
    private String cancelReason;

    @Schema(description = "取消说明")
    private String cancelRemark;

    @Schema(description = "商品明细")
    private List<OrderItemVO> items;

    @Schema(description = "支付截止时间，仅待支付时有值")
    private LocalDateTime payExpireTime;

    @Schema(description = "下单时间")
    private LocalDateTime createTime;

    @Schema(description = "支付时间")
    private LocalDateTime payTime;

    @Schema(description = "商户接单时间")
    private LocalDateTime acceptTime;

    @Schema(description = "骑手接单时间")
    private LocalDateTime riderAcceptTime;

    @Schema(description = "取货时间")
    private LocalDateTime pickupTime;

    @Schema(description = "送达时间")
    private LocalDateTime finishTime;

    @Schema(description = "取消时间")
    private LocalDateTime cancelTime;
}
