package com.delivery.common.mq.message;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 数据库扣库存消息（接口文档 7.8）
 * <p>
 * 下单时库存已经在 Redis 里预扣了（以 Redis 为准），order-service 在建单的本地事务里把这条消息写进本地消息表，
 * 提交后发出；merchant-service 消费后把扣减落到 MySQL 并写扣减流水。
 * 消费端靠 t_stock_log 唯一键 (order_id, goods_id, type) 幂等，重复投递没关系。
 */
@Data
@Schema(description = "数据库扣库存消息")
public class StockDeductMsg implements Serializable {

    @Schema(description = "订单ID")
    private Long orderId;

    @Schema(description = "商户ID")
    private Long merchantId;

    @Schema(description = "扣减的商品，quantity 为正数")
    private List<StockRestoreMsg.Item> items;
}
