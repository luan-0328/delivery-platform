package com.delivery.api.merchant.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 商户简要信息
 */
@Data
@Schema(description = "商户简要信息")
public class MerchantBriefDTO implements Serializable {

    @Schema(description = "商户ID")
    private Long merchantId;

    @Schema(description = "商户账号ID")
    private Long userId;

    @Schema(description = "店名")
    private String name;

    @Schema(description = "店铺地址")
    private String address;

    @Schema(description = "经度")
    private BigDecimal lng;

    @Schema(description = "纬度")
    private BigDecimal lat;

    @Schema(description = "营业状态：1营业 0打烊")
    private Integer businessStatus;
}
