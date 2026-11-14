package com.delivery.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.delivery.order.entity.Payment;
import org.apache.ibatis.annotations.Mapper;

/** t_payment */
@Mapper
public interface PaymentMapper extends BaseMapper<Payment> {
}
