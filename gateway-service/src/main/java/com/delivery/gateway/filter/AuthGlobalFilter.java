package com.delivery.gateway.filter;

import com.delivery.common.core.constant.AuthConstants;
import com.delivery.common.core.context.LoginUser;
import com.delivery.common.core.exception.CommonErrorCode;
import com.delivery.common.core.jwt.JwtUtil;
import com.delivery.common.core.security.InternalAuthProperties;
import com.delivery.gateway.config.AuthProperties;
import com.delivery.gateway.util.ResponseUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * 网关鉴权（开发文档 9.3）
 * <ol>
 *     <li>删掉客户端自带的 X-User-Id、X-User-Role，防止伪造身份；</li>
 *     <li>命中 deny（/*&#47;internal/**）→ 403；</li>
 *     <li>命中 whitelist → 放行；</li>
 *     <li>取 Authorization: Bearer xxx，没有 → 401；</li>
 *     <li>JwtUtil.parseToken 解析，失败 → 401；</li>
 *     <li>查 Redis 黑名单 auth:token:black:{jti}，存在说明已退出登录 → 401；</li>
 *     <li>把 userId、role 写进请求头转发给下游。</li>
 * </ol>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuthGlobalFilter implements GlobalFilter, Ordered {

    private static final AntPathMatcher MATCHER = new AntPathMatcher();

    private final AuthProperties authProperties;
    private final InternalAuthProperties internalAuthProperties;
    private final JwtUtil jwtUtil;
    private final ObjectMapper objectMapper;
    private final ReactiveStringRedisTemplate redisTemplate;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        // 客户端自带的身份头和服务间凭证一律删掉；凭证由网关自己加上（开发文档 9.7），白名单请求也要带，否则下游直接 403
        ServerHttpRequest request = exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.remove(AuthConstants.HEADER_USER_ID);
                    headers.remove(AuthConstants.HEADER_USER_ROLE);
                    headers.set(InternalAuthProperties.HEADER, internalAuthProperties.getToken());
                })
                .build();
        String path = request.getPath().value();

        if (matches(authProperties.getDeny(), path)) {
            log.warn("拒绝外部访问内部接口 {}", path);
            return ResponseUtils.write(exchange.getResponse(), objectMapper, CommonErrorCode.FORBIDDEN);
        }
        if (matches(authProperties.getWhitelist(), path)) {
            return chain.filter(exchange.mutate().request(request).build());
        }

        String authorization = request.getHeaders().getFirst(AuthConstants.AUTHORIZATION);
        if (!StringUtils.hasText(authorization) || !authorization.startsWith(AuthConstants.BEARER_PREFIX)) {
            return ResponseUtils.write(exchange.getResponse(), objectMapper, CommonErrorCode.UNAUTHORIZED);
        }
        String token = authorization.substring(AuthConstants.BEARER_PREFIX.length()).trim();

        LoginUser user;
        try {
            user = jwtUtil.parseToken(token);
        } catch (Exception e) {
            log.debug("token 校验失败 path={} reason={}", path, e.getMessage());
            return ResponseUtils.write(exchange.getResponse(), objectMapper, CommonErrorCode.UNAUTHORIZED);
        }
        if (user == null || user.getUserId() == null || user.getRole() == null) {
            return ResponseUtils.write(exchange.getResponse(), objectMapper, CommonErrorCode.UNAUTHORIZED);
        }

        ServerHttpRequest authed = request.mutate()
                .header(AuthConstants.HEADER_USER_ID, String.valueOf(user.getUserId()))
                .header(AuthConstants.HEADER_USER_ROLE, user.getRole().name())
                .build();

        // 第 6 步：查退出登录黑名单（Key 由 user-service 退出登录时写入）
        final LoginUser loginUser = user;
        return isBlacklisted(loginUser.getJti())
                .flatMap(black -> {
                    if (black) {
                        log.debug("token 已退出登录 userId={} jti={}", loginUser.getUserId(), loginUser.getJti());
                        return ResponseUtils.write(exchange.getResponse(), objectMapper, CommonErrorCode.UNAUTHORIZED);
                    }
                    return chain.filter(exchange.mutate().request(authed).build());
                });
    }

    /**
     * Redis 挂了时放行（fail-open）：只影响"已退出的 token 在过期前还能用"，
     * 比 Redis 一挂所有接口都 401 好。对安全要求更高的系统可以改成拒绝。
     */
    private Mono<Boolean> isBlacklisted(String jti) {
        if (!StringUtils.hasText(jti)) {
            return Mono.just(false);
        }
        return redisTemplate.hasKey(AuthConstants.TOKEN_BLACK_PREFIX + jti)
                .onErrorResume(e -> {
                    log.warn("查询 token 黑名单失败，放行 jti={} reason={}", jti, e.toString());
                    return Mono.just(false);
                });
    }

    private boolean matches(List<String> patterns, String path) {
        return patterns.stream().anyMatch(p -> MATCHER.match(p, path));
    }

    /**
     * 在路由转发和 Sentinel 限流之前执行，限流规则才能按 X-User-Id 做热点参数限流
     */
    @Override
    public int getOrder() {
        return -100;
    }
}
