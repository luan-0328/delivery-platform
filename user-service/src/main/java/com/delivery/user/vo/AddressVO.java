package com.delivery.user.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 收货地址
 */
@Data
@Schema(description = "收货地址")
public class AddressVO {

    @Schema(description = "地址ID")
    private Long id;

    @Schema(description = "联系人")
    private String contact;

    @Schema(description = "联系电话")
    private String phone;

    @Schema(description = "详细地址")
    private String address;

    @Schema(description = "经度")
    private BigDecimal lng;

    @Schema(description = "纬度")
    private BigDecimal lat;

    @Schema(description = "是否默认地址")
    private Boolean isDefault;
}
