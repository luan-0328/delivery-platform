package com.delivery.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 创建订单请求
 */
@Data
@Schema(description = "创建订单请求")
public class CreateOrderReq {

    @Schema(description = "防重复提交ID，进入确认页时生成的 UUID", requiredMode = Schema.RequiredMode.REQUIRED, example = "6f1c2a3e-0b7d-4c55-9e6a-1d2f3a4b5c6d")
    @NotBlank(message = "requestId 不能为空")
    @Size(min = 8, max = 64, message = "requestId 长度为 8~64 位")
    private String requestId;

    @Schema(description = "商户ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1850000000000000101")
    @NotNull(message = "商户ID不能为空")
    private Long merchantId;

    @Schema(description = "收货地址ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1850000000000000201")
    @NotNull(message = "收货地址不能为空")
    private Long addressId;

    @Schema(description = "商品列表，1~20 项", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "至少选择一件商品")
    @Size(max = 20, message = "一次最多 20 种商品")
    @Valid
    private List<CreateOrderItemReq> items;

    @Schema(description = "备注", example = "放门口就行")
    @Size(max = 100, message = "备注最多 100 位")
    private String remark;
}
