package com.delivery.order.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
@Schema(description = "抢购结果")
public class SeckillResultVO {

    public static final String NONE = "NONE";
    public static final String QUEUING = "QUEUING";
    public static final String SUCCESS = "SUCCESS";
    public static final String FAILED = "FAILED";

    @Schema(description = "NONE 没抢过 / QUEUING 排队中 / SUCCESS 成功 / FAILED 失败")
    private String status;

    @Schema(description = "QUEUING（抢购接口返回时）和 SUCCESS 时有值")
    private Long orderId;

    @Schema(description = "FAILED 时的原因")
    private String message;
}
