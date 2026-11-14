package com.delivery.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 修改个人信息请求（只更新传了的字段）
 */
@Data
@Schema(description = "修改个人信息请求（只更新传了的字段）")
public class UpdateUserReq {

    @Schema(description = "昵称")
    @Size(max = 20, message = "昵称最多 20 位")
    private String nickname;

    @Schema(description = "手机号")
    @Pattern(regexp = "^1\\d{10}$", message = "手机号格式不正确")
    private String phone;
}
