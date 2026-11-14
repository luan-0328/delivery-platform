package com.delivery.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "抢购")
public class SeckillBuyReq {

    /** 活动页提前选好，由消费者异步校验（抢购接口全程不查库、不调 Feign） */
    @NotNull(message = "收货地址不能为空")
    private Long addressId;
}
