package com.delivery.merchant.dto;

import com.delivery.common.core.model.PageReq;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 我的商品列表查询
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "我的商品列表查询")
public class GoodsQueryReq extends PageReq {

    @Schema(description = "状态：1上架 0下架，不传查全部")
    private Integer status;
}
