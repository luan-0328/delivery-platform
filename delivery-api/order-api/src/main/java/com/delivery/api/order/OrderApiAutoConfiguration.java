package com.delivery.api.order;

import com.delivery.api.order.fallback.OrderClientFallbackFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.context.annotation.Bean;

/**
 * 注册 OrderClient 的降级工厂（FeignClient 的 fallbackFactory 必须是 Spring Bean）
 */
@AutoConfiguration
@ConditionalOnClass(FallbackFactory.class)
public class OrderApiAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public OrderClientFallbackFactory orderClientFallbackFactory() {
        return new OrderClientFallbackFactory();
    }
}
