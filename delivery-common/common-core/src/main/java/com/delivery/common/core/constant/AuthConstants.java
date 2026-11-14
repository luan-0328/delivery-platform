package com.delivery.common.core.constant;

/**
 * 鉴权相关常量
 */
public final class AuthConstants {

    private AuthConstants() {
    }

    /** 客户端携带 token 的请求头 */
    public static final String AUTHORIZATION = "Authorization";

    /** token 前缀 */
    public static final String BEARER_PREFIX = "Bearer ";

    /** 网关解析 token 后透传给下游的用户ID */
    public static final String HEADER_USER_ID = "X-User-Id";

    /** 网关解析 token 后透传给下游的角色 */
    public static final String HEADER_USER_ROLE = "X-User-Role";

    /** JWT 中存放角色的 claim 名 */
    public static final String CLAIM_ROLE = "role";

    /**
     * 退出登录的 token 黑名单 Key 前缀，完整 Key = 前缀 + jti。
     * <p>
     * 放在 common-core 而不是 RedisKeys：网关没有引入 common-redis（不需要 Redisson），但也要查黑名单。
     * 业务代码里仍然用 {@code RedisKeys.tokenBlack(jti)}。
     */
    public static final String TOKEN_BLACK_PREFIX = "auth:token:black:";
}
