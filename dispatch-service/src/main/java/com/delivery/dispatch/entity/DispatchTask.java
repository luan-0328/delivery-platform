package com.delivery.dispatch.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 派单任务，表 t_dispatch_task
 */
@Data
@TableName("t_dispatch_task")
public class DispatchTask {

    /** 主键（雪花ID） */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 订单ID */
    private Long orderId;

    /** 商户ID */
    private Long merchantId;

    /** 商户名称 */
    private String merchantName;

    /** 商户地址 */
    private String merchantAddress;

    /** 商户经度（派单中心点） */
    private BigDecimal merchantLng;

    /** 商户纬度 */
    private BigDecimal merchantLat;

    /** 收货地址 */
    private String receiverAddress;

    /** 收货经度 */
    private BigDecimal receiverLng;

    /** 收货纬度 */
    private BigDecimal receiverLat;

    /** 配送费 */
    private BigDecimal deliveryFee;

    /** 派单状态：10等待抢单 20已被抢 30超时未被抢 90已取消 */
    private Integer status;

    /** 抢到的骑手ID */
    private Long riderId;

    /** 当前搜索半径（米） */
    private Integer radius;

    /** 第几轮派单 */
    private Integer round;

    /** 抢单时间 */
    private LocalDateTime grabTime;

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /** 更新时间 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
