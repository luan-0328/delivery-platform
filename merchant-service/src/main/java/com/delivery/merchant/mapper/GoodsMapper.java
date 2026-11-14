package com.delivery.merchant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.delivery.merchant.entity.Goods;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

@Mapper
public interface GoodsMapper extends BaseMapper<Goods> {

    /**
     * 按 id 升序加行锁（库存落库、回补、商户改库存都先调它）
     * <ul>
     *     <li>同一个商品上的这几种操作排队执行，"先查扣减流水、再决定扣不扣"中间不会插进别的操作；</li>
     *     <li>大家都按 id 升序加锁，不会互相等待造成死锁；</li>
     *     <li>不加 deleted = 0：回补时要靠它拿到 merchantId，商品被删了也要能查到。</li>
     * </ul>
     */
    @Select("<script>SELECT * FROM t_goods WHERE id IN "
            + "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach> "
            + "ORDER BY id FOR UPDATE</script>")
    List<Goods> selectForUpdate(@Param("ids") Collection<Long> ids);

    /**
     * 扣库存（接口文档 7.8，把 Redis 的预扣落到 MySQL）
     * <ul>
     *     <li>{@code stock = stock - ?} 在数据库里算，不要先查出来在 Java 里减完再写回去（两个请求会互相覆盖）；</li>
     *     <li>{@code stock >= ?} 保证不会扣成负数：库存不够时影响 0 行，这是"缺货"的兜底判断；</li>
     *     <li>自定义 SQL 不会自动加逻辑删除条件，要自己写 {@code deleted = 0}。</li>
     * </ul>
     *
     * @return 影响行数，0 表示库存不足（或商品已删除）
     */
    @Update("UPDATE t_goods SET stock = stock - #{quantity} "
            + "WHERE id = #{goodsId} AND stock >= #{quantity} AND deleted = 0")
    int deductStock(@Param("goodsId") Long goodsId, @Param("quantity") Integer quantity);

    /**
     * 回补库存（接口文档 7.5）。商品已删除时影响 0 行，调用方忽略即可
     */
    @Update("UPDATE t_goods SET stock = stock + #{quantity} WHERE id = #{goodsId} AND deleted = 0")
    int restoreStock(@Param("goodsId") Long goodsId, @Param("quantity") Integer quantity);

    /**
     * 商户改库存（接口文档 2.9 / 2.10）：按差值加减，不直接覆盖。
     * 覆盖的话会把还没落库的下单扣减一起抹掉，见 StockServiceImpl#adjust
     */
    @Update("UPDATE t_goods SET stock = stock + #{delta} WHERE id = #{goodsId}")
    int addStock(@Param("goodsId") Long goodsId, @Param("delta") Integer delta);
}
