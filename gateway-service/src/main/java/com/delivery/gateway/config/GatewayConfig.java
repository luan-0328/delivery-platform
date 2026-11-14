package com.delivery.gateway.config;

import com.alibaba.csp.sentinel.adapter.gateway.sc.callback.GatewayCallbackManager;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeException;
import com.delivery.common.core.exception.CommonErrorCode;
import com.delivery.common.core.result.Result;
import com.delivery.common.core.security.InternalAuthProperties;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.server.ServerResponse;

/**
 * 网关配置
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({AuthProperties.class, InternalAuthProperties.class})
public class GatewayConfig {

    /** 服务间凭证没配就启动失败：否则转发出去的请求全部被下游 403 */
    @Bean
    public ApplicationRunner checkInternalAuth(InternalAuthProperties internalAuthProperties) {
        return args -> internalAuthProperties.requireConfigured();
    }

    /**
     * Sentinel 网关限流 / 熔断时的返回：限流 429，熔断 503（HTTP 200 + Result JSON）
     * <p>
     * 用 ApplicationRunner 在启动完成后设置，避免被 SCA 的默认处理器覆盖。
     */
    @Bean
    public ApplicationRunner sentinelGatewayBlockHandler() {
        return args -> GatewayCallbackManager.setBlockHandler((exchange, t) -> {
            CommonErrorCode errorCode = t instanceof DegradeException
                    ? CommonErrorCode.SERVICE_UNAVAILABLE : CommonErrorCode.TOO_MANY_REQUESTS;
            return ServerResponse.status(HttpStatus.OK)
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(Result.fail(errorCode));
        });
    }
}
