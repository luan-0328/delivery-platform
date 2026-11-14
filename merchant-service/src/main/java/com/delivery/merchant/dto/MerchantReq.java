package com.delivery.merchant.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalTime;

/**
 * 创建/修改商户档案请求
 */
@Data
@Schema(description = "创建/修改商户档案请求")
public class MerchantReq {

    @Schema(description = "店名", requiredMode = Schema.RequiredMode.REQUIRED, example = "社区便利店")
    @NotBlank(message = "店名不能为空")
    @Size(max = 30, message = "店名最多 30 位")
    private String name;

    @Schema(description = "联系电话", requiredMode = Schema.RequiredMode.REQUIRED, example = "13900000001")
    @NotBlank(message = "联系电话不能为空")
    @Size(max = 20, message = "联系电话最多 20 位")
    private String phone;

    @Schema(description = "店铺地址", requiredMode = Schema.RequiredMode.REQUIRED, example = "幸福小区 3 号楼底商")
    @NotBlank(message = "店铺地址不能为空")
    @Size(max = 200, message = "地址最多 200 位")
    private String address;

    @Schema(description = "经度", requiredMode = Schema.RequiredMode.REQUIRED, example = "116.397128")
    @NotNull(message = "经度不能为空")
    @DecimalMin(value = "-180", message = "经度范围 -180~180")
    @DecimalMax(value = "180", message = "经度范围 -180~180")
    private BigDecimal lng;

    @Schema(description = "纬度", requiredMode = Schema.RequiredMode.REQUIRED, example = "39.916527")
    @NotNull(message = "纬度不能为空")
    @DecimalMin(value = "-90", message = "纬度范围 -90~90")
    @DecimalMax(value = "90", message = "纬度范围 -90~90")
    private BigDecimal lat;

    @Schema(description = "开店时间 HH:mm", example = "09:00")
    @JsonFormat(pattern = "HH:mm")
    private LocalTime openTime;

    @Schema(description = "关店时间 HH:mm", example = "22:00")
    @JsonFormat(pattern = "HH:mm")
    private LocalTime closeTime;
}
