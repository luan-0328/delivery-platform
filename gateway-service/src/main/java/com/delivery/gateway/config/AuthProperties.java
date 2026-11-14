package com.delivery.gateway.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * 网关鉴权配置，对应 yml 里的 delivery.auth；路径支持 Ant 通配符，包含服务名前缀
 */
@Data
@ConfigurationProperties(prefix = "delivery.auth")
public class AuthProperties {

    /** 不需要登录的路径，如 /user-service/auth/login */
    private List<String> whitelist = new ArrayList<>();

    /** 禁止外部访问的路径，如 /*&#47;internal/** */
    private List<String> deny = new ArrayList<>();
}
