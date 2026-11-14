package com.delivery.api.user;

import com.delivery.api.user.fallback.UserClientFallbackFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.context.annotation.Bean;

/**
 * 注册 UserClient 的降级工厂（FeignClient 的 fallbackFactory 必须是 Spring Bean）
 */
@AutoConfiguration
@ConditionalOnClass(FallbackFactory.class)
public class UserApiAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public UserClientFallbackFactory userClientFallbackFactory() {
        return new UserClientFallbackFactory();
    }
}
