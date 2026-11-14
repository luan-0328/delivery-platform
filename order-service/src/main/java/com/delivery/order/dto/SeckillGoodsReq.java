package com.delivery.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Schema(description = "新增 / 修改秒杀商品")
public class SeckillGoodsReq {

    @NotBlank(message = "商品名不能为空")
    @Size(max = 30, message = "商品名最多 30 位")
    private String name;

    @NotNull(message = "原价不能为空")
    @DecimalMin(value = "0.01", message = "原价最低 0.01")
    @DecimalMax(value = "9999.99", message = "原价最高 9999.99")
    @Digits(integer = 4, fraction = 2, message = "原价最多 2 位小数")
    private BigDecimal originalPrice;

    @NotNull(message = "秒杀价不能为空")
    @DecimalMin(value = "0.01", message = "秒杀价最低 0.01")
    @DecimalMax(value = "9999.99", message = "秒杀价最高 9999.99")
    @Digits(integer = 4, fraction = 2, message = "秒杀价最多 2 位小数")
    private BigDecimal seckillPrice;

    @NotNull(message = "库存不能为空")
    @Min(value = 1, message = "库存至少为 1")
    @Max(value = 99999, message = "库存最多 99999")
    private Integer totalStock;

    @NotNull(message = "开始时间不能为空")
    private LocalDateTime startTime;

    @NotNull(message = "结束时间不能为空")
    private LocalDateTime endTime;
}
