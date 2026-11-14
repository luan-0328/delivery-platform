package com.delivery.common.mq.message;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.UUID;

/**
 * MQ 消息统一包装
 *
 * @param <T> 具体载荷，如 OrderTimeoutMsg
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MqMessage<T> implements Serializable {

    /** 消息ID（UUID），消费幂等用 */
    private String messageId;

    /** 业务唯一键，一般是 orderId */
    private String bizKey;

    /** 发送时间戳（毫秒） */
    private Long timestamp;

    /** 载荷 */
    private T data;

    public static <T> MqMessage<T> of(Object bizKey, T data) {
        return new MqMessage<>(UUID.randomUUID().toString(), String.valueOf(bizKey), System.currentTimeMillis(), data);
    }
}
