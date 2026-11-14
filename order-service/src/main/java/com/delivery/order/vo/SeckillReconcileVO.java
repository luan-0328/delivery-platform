package com.delivery.order.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "秒杀对账")
public class SeckillReconcileVO {

    private Integer totalStock;

    @Schema(description = "MySQL 剩余库存")
    private Integer mysqlStock;

    @Schema(description = "Redis 剩余库存，活动结束一天后 key 过期，为 null")
    private Integer redisStock;

    @Schema(description = "没有被取消的抢购单数量")
    private Integer activeOrders;

    @Schema(description = "还没建单的待发消息数量，大于 0 时 Redis 比 MySQL 少是正常的")
    private Integer pending;

    @Schema(description = "total - mysql = activeOrders，并且 mysql - pending = redis（Redis 已过期时不比）")
    private Boolean consistent;
}
