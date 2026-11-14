package com.delivery.common.cloud;

import com.alibaba.csp.sentinel.adapter.spring.webmvc_v6x.callback.BlockExceptionHandler;
import com.delivery.common.cloud.feign.FeignUserHeaderInterceptor;
import com.delivery.common.cloud.sentinel.SentinelBlockHandler;
import com.delivery.common.core.security.InternalAuthProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import feign.RequestInterceptor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 微服务公共配置：Feign 透传用户、Sentinel Web 限流统一返回
 */
@AutoConfiguration
@EnableConfigurationProperties(InternalAuthProperties.class)
public class CommonCloudAutoConfiguration {

    @Bean
    @ConditionalOnClass(RequestInterceptor.class)
    public FeignUserHeaderInterceptor feignUserHeaderInterceptor(InternalAuthProperties internalAuthProperties) {
        internalAuthProperties.requireConfigured();
        return new FeignUserHeaderInterceptor(internalAuthProperties);
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(BlockExceptionHandler.class)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class SentinelWebConfig {

        @Bean
        @ConditionalOnMissingBean(BlockExceptionHandler.class)
        public BlockExceptionHandler sentinelBlockHandler(ObjectMapper objectMapper) {
            return new SentinelBlockHandler(objectMapper);
        }
    }
}
