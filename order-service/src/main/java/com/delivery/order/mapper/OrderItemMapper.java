package com.delivery.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.delivery.order.entity.OrderItem;
import org.apache.ibatis.annotations.Mapper;

/** t_order_item */
@Mapper
public interface OrderItemMapper extends BaseMapper<OrderItem> {
}
