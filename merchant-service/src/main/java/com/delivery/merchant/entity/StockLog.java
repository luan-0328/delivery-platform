package com.delivery.merchant.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 库存变更流水（落库、回补的幂等依据），表 t_stock_log
 */
@Data
@TableName("t_stock_log")
public class StockLog {

    /** 主键（雪花ID） */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 订单ID；商户调整（type = 3）时存这次调整自己的雪花 id */
    private Long orderId;

    /** 商品ID */
    private Long goodsId;

    /** 变更数量：负数扣减，正数回补；0 表示这一行只是标记、库存没动（缺货、空回滚，见接口文档 7.5、7.6） */
    private Integer changeNum;

    /** 类型：1扣减 2回补 3商户调整 */
    private Integer type;

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
