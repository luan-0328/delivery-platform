package com.delivery.common.core.jwt;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JWT 配置，对应 yml 里的 delivery.jwt（gateway-service、user-service 已配置相同的值）
 */
@Data
@ConfigurationProperties(prefix = "delivery.jwt")
public class JwtProperties {

    /** HMAC 密钥，至少 32 字节 */
    private String secret;

    /** 过期时间（分钟） */
    private Long expireMinutes = 1440L;
}
