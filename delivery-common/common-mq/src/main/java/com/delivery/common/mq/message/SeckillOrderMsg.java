package com.delivery.common.mq.message;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 秒杀建单消息（接口文档 7.7）：Redis 已经扣完库存，消费者扣 MySQL 库存并创建订单
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SeckillOrderMsg implements Serializable {

    /** 抢购时提前生成的订单 id，重发时不变 */
    private Long orderId;

    private Long seckillGoodsId;

    private Long userId;

    private Long addressId;
}
