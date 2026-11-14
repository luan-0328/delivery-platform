package com.delivery.dispatch.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.delivery.dispatch.entity.DispatchTask;
import com.delivery.dispatch.vo.AvailableTaskVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 派单任务 t_dispatch_task（uk_order：一个订单只有一个派单任务）
 */
@Mapper
public interface DispatchTaskMapper extends BaseMapper<DispatchTask> {

    /**
     * 5.1 可抢订单：推送给过这个骑手（t_dispatch_notify 里有他的记录）、并且任务还在等待抢单（status = 10）。
     * <ul>
     *     <li>JOIN：任务表 × 推送记录，只留 rider_id = 这个骑手 的推送；</li>
     *     <li>同一个任务可能推送给他好几轮（5.5 扩大半径时又推了一次），子查询只取他<b>轮次最大</b>的那条，
     *         否则同一个订单会在列表里出现好几次；距离也用最新一轮的；</li>
     *     <li>列名用 AS 起成 VO 字段对应的下划线名，map-underscore-to-camel-case 会自动映射到 AvailableTaskVO
     *         （distance_to_merchant → distanceToMerchant）；</li>
     *     <li>这两张表没有 deleted 列，不用加逻辑删除条件；10 是 DispatchStatus.WAITING。</li>
     * </ul>
     * 索引：JOIN 走 t_dispatch_notify.idx_rider，子查询走 uk_task_rider_round (task_id, rider_id, round)。
     */
    @Select("""
            SELECT t.order_id, t.merchant_name, t.merchant_address, t.merchant_lng, t.merchant_lat,
                   t.receiver_address, t.receiver_lng, t.receiver_lat, t.delivery_fee,
                   n.distance AS distance_to_merchant, t.create_time
            FROM t_dispatch_task t
            JOIN t_dispatch_notify n ON n.task_id = t.id AND n.rider_id = #{riderId}
            WHERE t.status = 10
              AND n.round = (SELECT MAX(n2.round) FROM t_dispatch_notify n2
                             WHERE n2.task_id = t.id AND n2.rider_id = #{riderId})
            ORDER BY t.create_time DESC
            LIMIT 20
            """)
    List<AvailableTaskVO> selectAvailable(@Param("riderId") Long riderId);
}
