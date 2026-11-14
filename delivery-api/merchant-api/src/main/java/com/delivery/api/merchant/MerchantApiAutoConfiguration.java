package com.delivery.api.merchant;

import com.delivery.api.merchant.fallback.MerchantClientFallbackFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.context.annotation.Bean;

/**
 * 注册 MerchantClient 的降级工厂（FeignClient 的 fallbackFactory 必须是 Spring Bean）
 */
@AutoConfiguration
@ConditionalOnClass(FallbackFactory.class)
public class MerchantApiAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public MerchantClientFallbackFactory merchantClientFallbackFactory() {
        return new MerchantClientFallbackFactory();
    }
}
