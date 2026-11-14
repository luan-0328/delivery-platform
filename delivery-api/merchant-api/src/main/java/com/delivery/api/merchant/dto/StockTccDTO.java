package com.delivery.api.merchant.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 库存预扣 Try / Cancel 请求（接口文档 6.2.3、6.2.4）
 * <p>
 * orderId 是这笔预扣的身份：调用方在 Try 之前生成，Try、Cancel 必须用同一个 orderId、同一组 items。
 * 幂等、空回滚、防悬挂都靠它判断。
 */
@Data
@Schema(description = "库存预扣请求")
public class StockTccDTO implements Serializable {

    @Schema(description = "订单ID（调用方提前生成的雪花 id）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "订单ID不能为空")
    private Long orderId;

    @Schema(description = "商户ID", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "商户ID不能为空")
    private Long merchantId;

    @Schema(description = "商品明细", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "商品明细不能为空")
    @Valid
    private List<StockItemDTO> items;
}
