package com.delivery.merchant.dto;

import com.delivery.common.core.model.PageReq;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 商户列表查询
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "商户列表查询")
public class MerchantQueryReq extends PageReq {

    @Schema(description = "按店名模糊匹配")
    private String keyword;

    @Schema(description = "只看营业中，默认 true")
    private Boolean onlyOpen;
}
