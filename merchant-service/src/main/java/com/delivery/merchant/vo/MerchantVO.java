package com.delivery.merchant.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalTime;

/**
 * 商户信息
 */
@Data
@Schema(description = "商户信息")
public class MerchantVO {

    @Schema(description = "商户ID")
    private Long id;

    @Schema(description = "店名")
    private String name;

    @Schema(description = "联系电话")
    private String phone;

    @Schema(description = "店铺地址")
    private String address;

    @Schema(description = "经度")
    private BigDecimal lng;

    @Schema(description = "纬度")
    private BigDecimal lat;

    @Schema(description = "营业状态：1营业 0打烊")
    private Integer businessStatus;

    @Schema(description = "开店时间")
    @JsonFormat(pattern = "HH:mm")
    private LocalTime openTime;

    @Schema(description = "关店时间")
    @JsonFormat(pattern = "HH:mm")
    private LocalTime closeTime;
}
