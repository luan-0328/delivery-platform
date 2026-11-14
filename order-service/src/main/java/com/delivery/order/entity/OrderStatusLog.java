package com.delivery.order.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 订单状态流水，表 t_order_status_log
 */
@Data
@TableName("t_order_status_log")
public class OrderStatusLog {

    /** 主键（雪花ID） */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 订单ID */
    private Long orderId;

    /** 原状态，创建时为空 */
    private Integer fromStatus;

    /** 新状态 */
    private Integer toStatus;

    /** 操作人ID，系统操作为空 */
    private Long operatorId;

    /** 操作人角色：USER/MERCHANT/RIDER/SYSTEM */
    private String operatorRole;

    /** 备注 */
    private String remark;

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
