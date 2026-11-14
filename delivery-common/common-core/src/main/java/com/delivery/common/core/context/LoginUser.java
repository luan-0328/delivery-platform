package com.delivery.common.core.context;

import com.delivery.common.core.enums.UserRole;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 当前登录用户（来自网关透传的请求头，或 JWT 解析结果）
 * <p>
 * jti、expireTime 只有 {@code JwtUtil.parseToken} 解析出来的才有值（网关查黑名单、退出登录时用）；
 * 下游服务从请求头还原的 LoginUser 只有 userId 和 role。
 */
@Data
@NoArgsConstructor
public class LoginUser {

    /** t_user.id */
    private Long userId;

    /** 角色 */
    private UserRole role;

    /** token 唯一标识（JWT 的 jti），退出登录时写进黑名单 */
    private String jti;

    /** token 过期时间 */
    private LocalDateTime expireTime;

    public LoginUser(Long userId, UserRole role) {
        this.userId = userId;
        this.role = role;
    }
}
