package com.delivery.common.web.config;

import com.delivery.common.core.security.InternalAuthProperties;
import com.delivery.common.web.handler.GlobalExceptionHandler;
import com.delivery.common.web.interceptor.UserContextInterceptor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Import;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Servlet 服务公共配置：引入 common-web 的服务自动生效，不需要包扫描
 */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@EnableConfigurationProperties(InternalAuthProperties.class)
@Import({GlobalExceptionHandler.class, JacksonConfig.class})
public class CommonWebAutoConfiguration implements WebMvcConfigurer {

    private final InternalAuthProperties internalAuthProperties;

    public CommonWebAutoConfiguration(InternalAuthProperties internalAuthProperties) {
        internalAuthProperties.requireConfigured();
        this.internalAuthProperties = internalAuthProperties;
    }

    /**
     * Swagger、actuator 不校验凭证：文档经网关聚合时网关也会带上凭证，直连看文档也方便；
     * actuator 留给 Prometheus 直接抓取（生产上 actuator 要么换管理端口、要么只在内网开放）。
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new UserContextInterceptor(internalAuthProperties))
                .addPathPatterns("/**")
                .excludePathPatterns("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/actuator/**", "/error");
    }
}
