package com.delivery.common.mq.message;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 缺货消息（接口文档 7.9）：merchant-service 落库扣库存时发现 MySQL 实际库存不够，通知 order-service 取消订单。
 * <p>
 * 正常情况下 Redis 预扣成功，MySQL 就一定够（MySQL 只会比 Redis 多，见开发文档"库存：Redis 预扣"）。
 * 只有 Redis 数据丢了又从 MySQL 重新加载这类情况才会出现，属于兜底。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "缺货消息")
public class StockShortageMsg implements Serializable {

    @Schema(description = "订单ID")
    private Long orderId;
}
