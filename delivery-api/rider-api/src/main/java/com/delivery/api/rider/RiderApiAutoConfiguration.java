package com.delivery.api.rider;

import com.delivery.api.rider.fallback.RiderClientFallbackFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.context.annotation.Bean;

/**
 * 注册 RiderClient 的降级工厂（FeignClient 的 fallbackFactory 必须是 Spring Bean）
 */
@AutoConfiguration
@ConditionalOnClass(FallbackFactory.class)
public class RiderApiAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public RiderClientFallbackFactory riderClientFallbackFactory() {
        return new RiderClientFallbackFactory();
    }
}
