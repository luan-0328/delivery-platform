package com.delivery.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 注册请求
 */
@Data
@Schema(description = "注册请求")
public class RegisterReq {

    @Schema(description = "登录名，4~20 位字母数字下划线", requiredMode = Schema.RequiredMode.REQUIRED, example = "zhangsan")
    @NotBlank(message = "用户名不能为空")
    @Pattern(regexp = "^[a-zA-Z0-9_]{4,20}$", message = "用户名为 4~20 位字母、数字或下划线")
    private String username;

    @Schema(description = "密码，6~20 位", requiredMode = Schema.RequiredMode.REQUIRED, example = "123456")
    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 20, message = "密码长度为 6~20 位")
    private String password;

    @Schema(description = "手机号", requiredMode = Schema.RequiredMode.REQUIRED, example = "13800000001")
    @NotBlank(message = "手机号不能为空")
    @Pattern(regexp = "^1\\d{10}$", message = "手机号格式不正确")
    private String phone;

    @Schema(description = "昵称，不传默认等于用户名", example = "张三")
    @Size(max = 20, message = "昵称最多 20 位")
    private String nickname;

    @Schema(description = "角色：USER/MERCHANT/RIDER", requiredMode = Schema.RequiredMode.REQUIRED, example = "USER")
    @NotBlank(message = "角色不能为空")
    @Pattern(regexp = "^(USER|MERCHANT|RIDER)$", message = "角色只能是 USER、MERCHANT、RIDER")
    private String role;
}
