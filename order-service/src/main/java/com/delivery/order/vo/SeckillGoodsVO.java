package com.delivery.order.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Schema(description = "秒杀商品")
public class SeckillGoodsVO {

    private Long id;

    private Long merchantId;

    private String merchantName;

    private String name;

    private BigDecimal originalPrice;

    private BigDecimal seckillPrice;

    private Integer totalStock;

    @Schema(description = "剩余库存，优先读 Redis（MySQL 有几秒延迟）")
    private Integer remainStock;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    @Schema(description = "当前用户是否已经抢过；商户接口里恒为 false")
    private Boolean bought;
}
