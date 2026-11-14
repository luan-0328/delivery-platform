package com.delivery.order.dto;

import com.delivery.common.core.model.PageReq;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 订单列表查询
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "订单列表查询")
public class OrderQueryReq extends PageReq {

    @Schema(description = "订单状态，不传查全部")
    private Integer status;
}
