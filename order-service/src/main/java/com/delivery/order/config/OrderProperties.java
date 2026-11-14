package com.delivery.order.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * 订单业务配置，对应 application.yml 里的 delivery.order.*
 * <p>
 * 用一个配置类集中管理，比在各处写 {@code @Value("${delivery.order.delivery-fee}")} 好找、好改。
 * <p>
 * <b>动态刷新</b>：deliveryFee、riderMaxOrders 放在 Nacos 的 order-service.yaml（原件 nacos-config/）。
 * Nacos 推送变更后 Spring Cloud 会重新绑定这个 Bean，业务代码每次都是 {@code orderProperties.getXxx()} 现取，
 * 所以下一个请求就用新值。<b>不要把值拷到别的字段里缓存</b>，否则刷新不到。
 */
@Data
@Component
@ConfigurationProperties(prefix = "delivery.order")
public class OrderProperties {

    /**
     * 支付超时（分钟）：下单后多久不支付自动取消。
     * <b>不能放 Nacos 热改</b>：这里算的是订单上的支付截止时间，真正触发取消的是延迟队列 TTL（OrderMqConfig 启动时定死），
     * 热改只会改前者，两边对不上。要改就改本地 yml、删掉 order.delay.queue 后重启
     */
    private long payTimeoutMinutes = 15;

    /** 固定配送费 */
    private BigDecimal deliveryFee = new BigDecimal("3.00");

    /** 骑手同时最多带几单（多单模式）：手上"骑手已接单 + 配送中"的订单达到这个数，就不能再抢 */
    private int riderMaxOrders = 6;
}
