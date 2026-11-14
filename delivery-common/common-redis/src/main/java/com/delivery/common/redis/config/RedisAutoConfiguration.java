package com.delivery.common.redis.config;

import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.redisson.config.SingleServerConfig;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.data.redis.RedisProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import org.springframework.util.StringUtils;

/**
 * Redis 公共配置
 * <ul>
 *     <li>StringRedisTemplate：Boot 自带，存字符串、计数、Geo 优先用它；</li>
 *     <li>RedisTemplate&lt;String, Object&gt;：value 用 JSON 序列化，缓存对象用；</li>
 *     <li>RedissonClient：分布式锁，连接信息复用 spring.data.redis。</li>
 * </ul>
 */
// 必须是 before：Boot 自带的 redisTemplate 是 RedisTemplate<Object, Object>，也带 @ConditionalOnMissingBean(name = "redisTemplate")，
// 谁先注册谁生效。写成 after 时本类的 Bean 会被跳过，注入 RedisTemplate<String, Object> 的服务启动失败
@AutoConfiguration(before = org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration.class)
public class RedisAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(name = "redisTemplate")
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory connectionFactory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);
        StringRedisSerializer keySerializer = new StringRedisSerializer();
        GenericJackson2JsonRedisSerializer valueSerializer = new GenericJackson2JsonRedisSerializer();
        // 默认的 ObjectMapper 不认识 LocalTime / LocalDateTime，缓存 MerchantVO、OrderDetailVO 会直接抛 SerializationException
        valueSerializer.configure(mapper -> {
            mapper.registerModule(new JavaTimeModule());
            // 时间存成可读字符串（字段上的 @JsonFormat 仍然生效），不存成数组/时间戳
            mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        });
        template.setKeySerializer(keySerializer);
        template.setHashKeySerializer(keySerializer);
        template.setValueSerializer(valueSerializer);
        template.setHashValueSerializer(valueSerializer);
        template.afterPropertiesSet();
        return template;
    }

    @Bean(destroyMethod = "shutdown")
    @ConditionalOnMissingBean
    public RedissonClient redissonClient(RedisProperties properties) {
        Config config = new Config();
        SingleServerConfig server = config.useSingleServer()
                .setAddress("redis://" + properties.getHost() + ":" + properties.getPort())
                .setDatabase(properties.getDatabase());
        if (StringUtils.hasText(properties.getPassword())) {
            server.setPassword(properties.getPassword());
        }
        return Redisson.create(config);
    }
}
