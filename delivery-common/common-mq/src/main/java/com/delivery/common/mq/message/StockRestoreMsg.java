package com.delivery.common.mq.message;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * 回补库存消息（接口文档 7.5）
 * <p>
 * order-service 取消订单时写进本地消息表，提交后发出；merchant-service 消费后回补 MySQL 和 Redis。
 * MySQL 靠 t_stock_log 的唯一键 (order_id, goods_id, type) 只回补一次，Redis 靠回补标记 stock:restored:{orderId} 只加一次，
 * 所以消息重复投递、定时任务重发都没关系。
 * <p>
 * 消息里总是带订单的全部商品，哪些要真的加回去由 merchant-service 按扣减流水判断（缺货的不加，见接口文档 7.5）。
 */
@Data
@Schema(description = "回补库存消息")
public class StockRestoreMsg implements Serializable {

    @Schema(description = "订单ID")
    private Long orderId;

    @Schema(description = "要回补的商品")
    private List<Item> items;

    /** 不直接用 merchant-api 的 StockItemDTO：common-mq 不依赖任何业务 api 模块 */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Item implements Serializable {

        @Schema(description = "商品ID")
        private Long goodsId;

        @Schema(description = "回补数量（正数）")
        private Integer quantity;
    }
}
