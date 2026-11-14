package com.delivery.merchant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.delivery.merchant.entity.StockLog;
import org.apache.ibatis.annotations.Mapper;

/**
 * 库存流水 t_stock_log，唯一键 uk_order_goods_type(order_id, goods_id, type)：
 * 同一订单同一商品，扣减（落库）、回补各最多一条，消息重复投递时插入会撞唯一键
 */
@Mapper
public interface StockLogMapper extends BaseMapper<StockLog> {
}
