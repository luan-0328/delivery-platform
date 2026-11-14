package com.delivery.merchant;

import com.delivery.api.order.client.OrderClient;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;

// 只注册要调用的 OrderClient（预扣兜底任务问订单在不在）；写 basePackages = "com.delivery.api" 会把自己的 MerchantClient 也注册进来
@EnableFeignClients(clients = OrderClient.class)
// 预扣在途记录兜底（support/StockPendingJob）
@EnableScheduling
@SpringBootApplication
public class MerchantApplication {

    public static void main(String[] args) {
        SpringApplication.run(MerchantApplication.class, args);
    }
}
