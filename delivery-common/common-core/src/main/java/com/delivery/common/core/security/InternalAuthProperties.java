package com.delivery.common.core.security;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * 服务间调用凭证，对应 yml 里的 delivery.internal-auth（6 个服务配同一个值，开发文档 9.7）
 * <p>
 * 为什么要有：下游服务只看 X-User-Id / X-User-Role 认人，/internal/** 只在网关拦。
 * 如果有人绕过网关直连服务端口，就能伪造任意用户、调任意内部接口。
 * 加上这个凭证后：只有网关转发的请求和服务间的 Feign 调用会带上它，没带或带错的请求下游一律 403。
 * <ul>
 *     <li>网关：先删掉客户端自带的，再给每个转发出去的请求加上；</li>
 *     <li>Feign：每次调用都加上（MQ 消费线程里没有登录用户，但凭证照样要带）；</li>
 *     <li>下游：{@code UserContextInterceptor} 第一步校验。</li>
 * </ul>
 * 这只是"别人不能直连"的最低一道防线，生产上还要网络隔离（服务端口不对外），更严格的做法是 mTLS。
 */
@Data
@ConfigurationProperties(prefix = "delivery.internal-auth")
public class InternalAuthProperties {

    /** 请求头名 */
    public static final String HEADER = "X-Internal-Token";

    /** 共享密钥，生产用环境变量 INTERNAL_TOKEN 覆盖 */
    private String token;

    /** 常量时间比较，避免按响应时间逐字符猜出密钥 */
    public boolean matches(String candidate) {
        if (!StringUtils.hasText(token) || candidate == null) {
            return false;
        }
        return MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8), candidate.getBytes(StandardCharsets.UTF_8));
    }

    /** 启动时检查：没配就直接起不来，免得上线后所有请求 403 才发现 */
    public void requireConfigured() {
        if (!StringUtils.hasText(token)) {
            throw new IllegalStateException("没有配置 delivery.internal-auth.token（服务间调用凭证），见开发文档 9.7");
        }
    }
}
