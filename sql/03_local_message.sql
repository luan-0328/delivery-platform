-- 增量脚本：已经执行过 02_schema.sql 的库，单独执行这一个文件即可（02 里也已经加了同样的建表语句）
-- 本地消息表：取消订单、商户拒单、超时取消时，"要回补库存"这件事和订单状态在同一个本地事务里写入，
-- 提交后再发 MQ；发送失败由定时任务重发，保证消息最终一定发出去（接口文档 3.0"回补库存：本地消息表"）
USE delivery_order;

CREATE TABLE IF NOT EXISTS `t_local_message` (
    `id` BIGINT NOT NULL COMMENT '主键（雪花ID）',
    `message_id` VARCHAR(64) NOT NULL COMMENT '消息ID（UUID），重发时不变',
    `biz_type` VARCHAR(32) NOT NULL COMMENT '业务类型，如 STOCK_RESTORE',
    `biz_key` VARCHAR(64) NOT NULL COMMENT '业务唯一键，一般是 orderId',
    `exchange` VARCHAR(128) NOT NULL COMMENT '交换机',
    `routing_key` VARCHAR(128) NOT NULL COMMENT '路由键',
    `payload` TEXT NOT NULL COMMENT '消息内容（JSON）',
    `status` TINYINT NOT NULL DEFAULT 0 COMMENT '0待发送 1已发送 2发送失败（超过重试次数，需人工处理）',
    `retry_count` INT NOT NULL DEFAULT 0 COMMENT '已重发次数',
    `next_retry_time` DATETIME NOT NULL COMMENT '下次重发时间',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY uk_message_id (message_id),
    KEY idx_status_retry (status, next_retry_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '本地消息表（和业务数据同一个事务写入，保证消息最终发出）';
