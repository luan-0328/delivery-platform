package com.delivery.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.delivery.order.entity.Order;
import org.apache.ibatis.annotations.Mapper;

/** t_order */
@Mapper
public interface OrderMapper extends BaseMapper<Order> {
}
