package com.delivery.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.delivery.order.entity.SeckillOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface SeckillOrderMapper extends BaseMapper<SeckillOrder> {

    /** 对账用：没有被取消的抢购单数量，应该等于 total_stock - stock */
    @Select("""
            SELECT COUNT(*) FROM t_seckill_order s
            JOIN t_order o ON o.id = s.order_id
            WHERE s.seckill_goods_id = #{goodsId} AND o.status <> 90 AND o.deleted = 0
            """)
    int countActive(@Param("goodsId") Long goodsId);
}
