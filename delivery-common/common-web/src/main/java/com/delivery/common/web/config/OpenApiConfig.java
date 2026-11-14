package com.delivery.common.web.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * Swagger 公共配置：每个服务的文档都带上 Bearer Token 输入框，
 * 在 Swagger UI 右上角 Authorize 填入登录返回的 token 即可调试需要鉴权的接口。
 */
@AutoConfiguration
public class OpenApiConfig {

    private static final String SCHEME = "Authorization";

    @Bean
    @ConditionalOnMissingBean
    public OpenAPI openAPI(@Value("${spring.application.name:delivery}") String appName) {
        return new OpenAPI()
                .info(new Info().title(appName + " 接口文档").version("1.0.0")
                        .description("社区即时配送调度平台"))
                .components(new Components().addSecuritySchemes(SCHEME, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(SCHEME));
    }
}
