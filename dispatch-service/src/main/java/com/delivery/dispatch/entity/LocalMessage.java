package com.delivery.dispatch.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 本地消息表 t_local_message（dispatch 库，sql/06_dispatch_local_message.sql）
 * <p>
 * 和业务数据在同一个本地事务里插入，保证"业务改了"和"要发这条消息"同时成立；提交后发 MQ，发不出去由定时任务重发。
 */
@Data
@TableName("t_local_message")
public class LocalMessage {

    /** 待发送 */
    public static final int STATUS_PENDING = 0;
    /** 已发送（Broker 已确认并路由到队列） */
    public static final int STATUS_SENT = 1;
    /** 超过最大重试次数，需要人工处理 */
    public static final int STATUS_FAILED = 2;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 消息ID（UUID）：重发时保持不变，消费端日志、去重都能对上 */
    private String messageId;

    /** 业务类型，如 STOCK_RESTORE */
    private String bizType;

    /** 业务唯一键，一般是 orderId */
    private String bizKey;

    private String exchange;

    private String routingKey;

    /** 消息内容 JSON（只存 data 部分，发送时再包一层 MqMessage） */
    private String payload;

    private Integer status;

    private Integer retryCount;

    private LocalDateTime nextRetryTime;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
