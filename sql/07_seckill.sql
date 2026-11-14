-- 增量脚本：秒杀（接口文档 3.15）。已经执行过 02_schema.sql 的库，单独执行这一个文件即可
-- 秒杀商品放在订单库：消费者扣库存和建订单在一个本地事务里完成，不用跨服务
USE delivery_order;

CREATE TABLE IF NOT EXISTS `t_seckill_goods` (
    `id` BIGINT NOT NULL COMMENT '主键（雪花ID）',
    `merchant_id` BIGINT NOT NULL COMMENT '商户ID',
    `merchant_name` VARCHAR(64) NOT NULL COMMENT '商户名称，秒杀页展示用',
    `name` VARCHAR(64) NOT NULL COMMENT '商品名',
    `original_price` DECIMAL(10,2) NOT NULL COMMENT '原价',
    `seckill_price` DECIMAL(10,2) NOT NULL COMMENT '秒杀价',
    `total_stock` INT NOT NULL COMMENT '活动总库存，对账用',
    `stock` INT NOT NULL COMMENT '剩余库存（权威账本），比 Redis 晚几秒是正常的',
    `start_time` DATETIME NOT NULL COMMENT '开始时间',
    `end_time` DATETIME NOT NULL COMMENT '结束时间',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删除 1已删除',
    PRIMARY KEY (`id`),
    KEY idx_merchant (merchant_id),
    KEY idx_end_time (end_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '秒杀商品';

CREATE TABLE IF NOT EXISTS `t_seckill_order` (
    `id` BIGINT NOT NULL COMMENT '主键（雪花ID）',
    `seckill_goods_id` BIGINT NOT NULL COMMENT '秒杀商品ID',
    `user_id` BIGINT NOT NULL COMMENT '用户ID',
    `order_id` BIGINT NOT NULL COMMENT '订单ID',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    -- 一人一单的最终防线，也是消费者的幂等依据。订单取消后这条记录也保留，所以不能重抢
    UNIQUE KEY uk_goods_user (seckill_goods_id, user_id),
    UNIQUE KEY uk_order (order_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '秒杀抢购记录';

ALTER TABLE `t_order`
    ADD COLUMN `order_type` TINYINT NOT NULL DEFAULT 0 COMMENT '订单类型：0普通 1秒杀' AFTER `request_id`;
