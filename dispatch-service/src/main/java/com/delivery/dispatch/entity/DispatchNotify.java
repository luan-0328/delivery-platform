package com.delivery.dispatch.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 派单推送记录，表 t_dispatch_notify
 */
@Data
@TableName("t_dispatch_notify")
public class DispatchNotify {

    /** 主键（雪花ID） */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 派单任务ID */
    private Long taskId;

    /** 订单ID */
    private Long orderId;

    /** 骑手ID */
    private Long riderId;

    /** 推送轮次 */
    private Integer round;

    /** 推送时骑手到商户的距离（米） */
    private Integer distance;

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
