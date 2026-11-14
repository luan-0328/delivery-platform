package com.delivery.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.delivery.order.entity.SeckillGoods;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/**
 * 自定义 SQL 不会自动加逻辑删除条件，要自己写 deleted = 0
 */
@Mapper
public interface SeckillGoodsMapper extends BaseMapper<SeckillGoods> {

    /** 兜底：就算 Redis 出错多放了请求进来，stock > 0 也保证 MySQL 不会扣成负数 */
    @Update("UPDATE t_seckill_goods SET stock = stock - 1 WHERE id = #{id} AND stock > 0 AND deleted = 0")
    int deductStock(@Param("id") Long id);

    @Update("UPDATE t_seckill_goods SET stock = stock + 1 WHERE id = #{id} AND stock < total_stock AND deleted = 0")
    int restoreStock(@Param("id") Long id);
}
