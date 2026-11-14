package com.delivery.order.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 订单，表 t_order
 */
@Data
@TableName("t_order")
public class Order {

    /** 主键（雪花ID） */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 订单号 */
    private String orderNo;

    /** 下单用户ID */
    private Long userId;

    /** 防重复提交ID（前端生成的 UUID），和 userId 联合唯一（uk_user_request），重复提交时用它查出第一次的订单 */
    private String requestId;

    /** 商户ID */
    private Long merchantId;

    /** 商户名称快照 */
    private String merchantName;

    /** 商户地址快照 */
    private String merchantAddress;

    /** 商户经度快照 */
    private BigDecimal merchantLng;

    /** 商户纬度快照 */
    private BigDecimal merchantLat;

    /** 骑手ID（t_rider.id） */
    private Long riderId;

    /** 订单类型：0普通 1秒杀。取消、超时时用它判断库存回补到哪张表 */
    private Integer orderType;

    /** 订单状态：10待支付 20待商户接单 30待骑手接单 40骑手已接单 50配送中 60已完成 90已取消 */
    private Integer status;

    /** 支付状态：0未支付 1已支付 2已退款 */
    private Integer payStatus;

    /** 商品金额 */
    private BigDecimal goodsAmount;

    /** 配送费 */
    private BigDecimal deliveryFee;

    /** 订单总额 = 商品金额 + 配送费 */
    private BigDecimal totalAmount;

    /** 收货人 */
    private String receiverName;

    /** 收货电话 */
    private String receiverPhone;

    /** 收货地址 */
    private String receiverAddress;

    /** 收货经度 */
    private BigDecimal receiverLng;

    /** 收货纬度 */
    private BigDecimal receiverLat;

    /** 备注 */
    private String remark;

    /** 取消原因：PAY_TIMEOUT/USER_CANCEL/MERCHANT_REJECT */
    private String cancelReason;

    /** 取消说明（用户或商户填写） */
    private String cancelRemark;

    /** 支付时间 */
    private LocalDateTime payTime;

    /** 商户接单时间 */
    private LocalDateTime acceptTime;

    /** 骑手接单时间 */
    private LocalDateTime riderAcceptTime;

    /** 取货时间 */
    private LocalDateTime pickupTime;

    /** 送达时间 */
    private LocalDateTime finishTime;

    /** 取消时间 */
    private LocalDateTime cancelTime;

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /** 更新时间 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    /** 逻辑删除：0未删除 1已删除 */
    @TableLogic
    private Integer deleted;
}
