package com.delivery.user.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 当前用户信息
 */
@Data
@Schema(description = "当前用户信息")
public class UserVO {

    @Schema(description = "用户ID")
    private Long userId;

    @Schema(description = "登录名")
    private String username;

    @Schema(description = "昵称")
    private String nickname;

    @Schema(description = "手机号（脱敏）", example = "138****0001")
    private String phone;

    @Schema(description = "角色")
    private String role;

    @Schema(description = "注册时间")
    private LocalDateTime createTime;
}
