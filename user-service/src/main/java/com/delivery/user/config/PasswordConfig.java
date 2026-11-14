package com.delivery.user.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 密码加密：只引入了 spring-security-crypto，没有引入完整的 Spring Security，不会多出登录页和过滤器
 * <p>
 * BCrypt 每次加密都带随机盐，同一个密码两次加密结果不一样，
 * 所以登录时不能 "WHERE password = 密文" 去查，只能先按用户名查出来再 {@code matches(明文, 密文)}。
 */
@Configuration
public class PasswordConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
