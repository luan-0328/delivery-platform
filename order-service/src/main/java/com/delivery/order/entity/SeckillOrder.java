package com.delivery.order.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 秒杀抢购记录，表 t_seckill_order。
 * 唯一索引 uk_goods_user 是一人一单的最终防线，也是消费者的幂等依据
 */
@Data
@TableName("t_seckill_order")
public class SeckillOrder {

    /** 主键（雪花ID） */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 秒杀商品ID */
    private Long seckillGoodsId;

    /** 用户ID */
    private Long userId;

    /** 订单ID */
    private Long orderId;

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
