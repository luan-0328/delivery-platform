package com.delivery.common.core.jwt;

import com.delivery.common.core.constant.AuthConstants;
import com.delivery.common.core.context.LoginUser;
import com.delivery.common.core.enums.UserRole;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.UUID;

/**
 * JWT 工具（jjwt 0.12）
 * <p>
 * gateway-service 的 AuthGlobalFilter 调 {@link #parseToken} 校验，user-service 登录时调 {@link #createToken} 签发。
 * 两个服务里都已经自动注册成 Bean（见 JwtAutoConfiguration），直接注入使用。
 * <p>
 * token 里放的内容（接口文档 1.2）：
 * <ul>
 *     <li>sub  = userId（字符串）</li>
 *     <li>role = 角色名，如 USER</li>
 *     <li>jti  = UUID，退出登录时把它放进 Redis 黑名单</li>
 *     <li>iat / exp = 签发时间 / 过期时间</li>
 * </ul>
 * 密钥和过期时间从 {@code delivery.jwt.secret}、{@code delivery.jwt.expire-minutes} 读，
 * gateway 和 user-service 必须配同一个 secret，否则网关验不过 user-service 签的 token。
 */
public class JwtUtil {

    /** HS256 要求密钥至少 256 位 = 32 字节，短了 jjwt 会抛 WeakKeyException */
    private static final int MIN_SECRET_BYTES = 32;

    private final JwtProperties properties;

    /** 密钥只算一次，不用每次签发、解析都重新生成 */
    private final SecretKey signKey;

    public JwtUtil(JwtProperties properties) {
        this.properties = properties;
        this.signKey = buildSignKey(properties.getSecret());
    }

    private static SecretKey buildSignKey(String secret) {
        byte[] bytes = secret == null ? new byte[0] : secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < MIN_SECRET_BYTES) {
            // 启动时就报错，比登录时才报 WeakKeyException 好排查
            throw new IllegalStateException("delivery.jwt.secret 至少 " + MIN_SECRET_BYTES + " 字节，当前 " + bytes.length);
        }
        return Keys.hmacShaKeyFor(bytes);
    }

    /**
     * 生成 token
     *
     * @param userId t_user.id，放进 subject
     * @param role   角色名（UserRole.name()），放进 claim "role"
     */
    public String createToken(Long userId, String role) {
        Date now = new Date();
        // 配置是分钟，Date 用毫秒
        Date expiryDate = new Date(now.getTime() + properties.getExpireMinutes() * 60_000L);
        return Jwts.builder()
                .subject(String.valueOf(userId))          // 标准声明：主题 (sub) = userId
                .claim(AuthConstants.CLAIM_ROLE, role)    // 自定义声明：角色
                .id(UUID.randomUUID().toString())         // 标准声明：唯一标识 (jti)，退出登录拉黑用
                .issuedAt(now)                            // 标准声明：签发时间 (iat)
                .expiration(expiryDate)                   // 标准声明：过期时间 (exp)
                .signWith(signKey, Jwts.SIG.HS256)        // 签名算法
                .compact();
    }

    /**
     * 解析并校验 token（签名、过期时间）
     *
     * @param token 不带 "Bearer " 前缀的 token
     * @return 登录用户，包含 userId、role、jti、expireTime
     * @throws RuntimeException token 无效、过期、签名不对、内容不完整时抛出，网关统一转成 401
     */
    public LoginUser parseToken(String token) {
        Claims claims = parseClaims(token);

        UserRole role = UserRole.of(claims.get(AuthConstants.CLAIM_ROLE, String.class));
        if (claims.getSubject() == null || role == null) {
            throw new IllegalArgumentException("token 缺少 sub 或 role");
        }

        LoginUser user = new LoginUser(Long.valueOf(claims.getSubject()), role);
        user.setJti(claims.getId());
        user.setExpireTime(LocalDateTime.ofInstant(claims.getExpiration().toInstant(), ZoneId.systemDefault()));
        return user;
    }

    /**
     * 从 token 中提取用户ID
     */
    public Long getUserIdFromToken(String token) {
        return Long.valueOf(parseClaims(token).getSubject());
    }

    /**
     * 解析 JWT 并获取 Claims（声明），签名不对或已过期会抛异常
     */
    private Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(signKey)          // 设置验证密钥
                .build()
                .parseSignedClaims(token)     // 解析并验证签名、过期时间
                .getPayload();                // 获取 Payload 中的 Claims
    }

    public JwtProperties getProperties() {
        return properties;
    }
}
