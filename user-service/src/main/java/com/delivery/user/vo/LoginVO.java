package com.delivery.user.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 登录结果
 */
@Data
@Schema(description = "登录结果")
public class LoginVO {

    @Schema(description = "JWT，放在请求头 Authorization: Bearer {token}")
    private String token;

    @Schema(description = "过期时间")
    private LocalDateTime expireTime;

    @Schema(description = "用户ID")
    private Long userId;

    @Schema(description = "登录名")
    private String username;

    @Schema(description = "昵称")
    private String nickname;

    @Schema(description = "角色")
    private String role;
}
