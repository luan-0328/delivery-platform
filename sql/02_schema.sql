-- 业务表结构（由表定义统一生成，实体类与此一一对应）
-- 执行前先执行 00_init_database.sql；可重复执行（DROP 后重建，会清空数据）

-- ==================== delivery_user ====================
USE delivery_user;

DROP TABLE IF EXISTS `t_user`;
CREATE TABLE `t_user` (
    `id` BIGINT NOT NULL COMMENT '主键（雪花ID）',
    `username` VARCHAR(32) NOT NULL COMMENT '登录名',
    `password` VARCHAR(100) NOT NULL COMMENT 'BCrypt 密文',
    `phone` VARCHAR(20) NULL COMMENT '手机号',
    `nickname` VARCHAR(32) NULL COMMENT '昵称',
    `role` VARCHAR(16) NOT NULL COMMENT '角色：USER/MERCHANT/RIDER/ADMIN',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1正常 0禁用',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删除 1已删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY uk_username (username)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '用户账号（用户/商户/骑手/管理员）';

DROP TABLE IF EXISTS `t_user_address`;
CREATE TABLE `t_user_address` (
    `id` BIGINT NOT NULL COMMENT '主键（雪花ID）',
    `user_id` BIGINT NOT NULL COMMENT '用户ID',
    `contact` VARCHAR(32) NOT NULL COMMENT '联系人',
    `phone` VARCHAR(20) NOT NULL COMMENT '联系电话',
    `address` VARCHAR(255) NOT NULL COMMENT '详细地址',
    `lng` DECIMAL(10,6) NOT NULL COMMENT '经度',
    `lat` DECIMAL(10,6) NOT NULL COMMENT '纬度',
    `is_default` TINYINT NOT NULL DEFAULT 0 COMMENT '是否默认：1是 0否',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删除 1已删除',
    PRIMARY KEY (`id`),
    KEY idx_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '用户收货地址';

-- ==================== delivery_merchant ====================
USE delivery_merchant;

DROP TABLE IF EXISTS `t_merchant`;
CREATE TABLE `t_merchant` (
    `id` BIGINT NOT NULL COMMENT '主键（雪花ID）',
    `user_id` BIGINT NOT NULL COMMENT '商户账号ID（t_user.id）',
    `name` VARCHAR(64) NOT NULL COMMENT '店名',
    `phone` VARCHAR(20) NULL COMMENT '联系电话',
    `address` VARCHAR(255) NOT NULL COMMENT '店铺地址',
    `lng` DECIMAL(10,6) NOT NULL COMMENT '经度',
    `lat` DECIMAL(10,6) NOT NULL COMMENT '纬度',
    `business_status` TINYINT NOT NULL DEFAULT 0 COMMENT '营业状态：1营业 0打烊',
    `open_time` TIME NULL COMMENT '开店时间',
    `close_time` TIME NULL COMMENT '关店时间',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删除 1已删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY uk_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '商户';

DROP TABLE IF EXISTS `t_goods`;
CREATE TABLE `t_goods` (
    `id` BIGINT NOT NULL COMMENT '主键（雪花ID）',
    `merchant_id` BIGINT NOT NULL COMMENT '商户ID',
    `name` VARCHAR(64) NOT NULL COMMENT '商品名',
    `price` DECIMAL(10,2) NOT NULL COMMENT '单价',
    `stock` INT NOT NULL DEFAULT 0 COMMENT '库存',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1上架 0下架',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删除 1已删除',
    PRIMARY KEY (`id`),
    KEY idx_merchant (merchant_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '商品';

DROP TABLE IF EXISTS `t_stock_log`;
CREATE TABLE `t_stock_log` (
    `id` BIGINT NOT NULL COMMENT '主键（雪花ID）',
    `order_id` BIGINT NOT NULL COMMENT '订单ID',
    `goods_id` BIGINT NOT NULL COMMENT '商品ID',
    `change_num` INT NOT NULL COMMENT '变更数量：负数扣减 正数回补',
    `type` TINYINT NOT NULL COMMENT '类型：1扣减 2回补',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY uk_order_goods_type (order_id, goods_id, type)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '库存变更流水（回补幂等）';

-- ==================== delivery_order ====================
USE delivery_order;

DROP TABLE IF EXISTS `t_order`;
CREATE TABLE `t_order` (
    `id` BIGINT NOT NULL COMMENT '主键（雪花ID）',
    `order_no` VARCHAR(32) NOT NULL COMMENT '订单号',
    `user_id` BIGINT NOT NULL COMMENT '下单用户ID',
    `request_id` VARCHAR(64) NULL COMMENT '防重复提交ID（前端进入确认页时生成的 UUID），和 user_id 联合唯一',
    `merchant_id` BIGINT NOT NULL COMMENT '商户ID',
    `merchant_name` VARCHAR(64) NOT NULL COMMENT '商户名称快照',
    `merchant_address` VARCHAR(255) NOT NULL COMMENT '商户地址快照',
    `merchant_lng` DECIMAL(10,6) NOT NULL COMMENT '商户经度快照',
    `merchant_lat` DECIMAL(10,6) NOT NULL COMMENT '商户纬度快照',
    `rider_id` BIGINT NULL COMMENT '骑手ID（t_rider.id）',
    `status` TINYINT NOT NULL COMMENT '订单状态：10待支付 20待商户接单 30待骑手接单 40骑手已接单 50配送中 60已完成 90已取消',
    `pay_status` TINYINT NOT NULL DEFAULT 0 COMMENT '支付状态：0未支付 1已支付 2已退款',
    `goods_amount` DECIMAL(10,2) NOT NULL COMMENT '商品金额',
    `delivery_fee` DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '配送费',
    `total_amount` DECIMAL(10,2) NOT NULL COMMENT '订单总额 = 商品金额 + 配送费',
    `receiver_name` VARCHAR(32) NOT NULL COMMENT '收货人',
    `receiver_phone` VARCHAR(20) NOT NULL COMMENT '收货电话',
    `receiver_address` VARCHAR(255) NOT NULL COMMENT '收货地址',
    `receiver_lng` DECIMAL(10,6) NOT NULL COMMENT '收货经度',
    `receiver_lat` DECIMAL(10,6) NOT NULL COMMENT '收货纬度',
    `remark` VARCHAR(255) NULL COMMENT '备注',
    `cancel_reason` VARCHAR(32) NULL COMMENT '取消原因：PAY_TIMEOUT/USER_CANCEL/MERCHANT_REJECT/DISPATCH_TIMEOUT',
    `cancel_remark` VARCHAR(255) NULL COMMENT '取消说明（用户或商户填写）',
    `pay_time` DATETIME NULL COMMENT '支付时间',
    `accept_time` DATETIME NULL COMMENT '商户接单时间',
    `rider_accept_time` DATETIME NULL COMMENT '骑手接单时间',
    `pickup_time` DATETIME NULL COMMENT '取货时间',
    `finish_time` DATETIME NULL COMMENT '送达时间',
    `cancel_time` DATETIME NULL COMMENT '取消时间',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删除 1已删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY uk_order_no (order_no),
    UNIQUE KEY uk_user_request (user_id, request_id),
    KEY idx_user (user_id),
    KEY idx_merchant_status (merchant_id, status),
    -- 抢单时数骑手手上的单（rider_id = ? AND status IN (40, 50)）、骑手订单列表都用它；最左列是 rider_id，只按骑手查也能用
    KEY idx_rider_status (rider_id, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '订单';

DROP TABLE IF EXISTS `t_order_item`;
CREATE TABLE `t_order_item` (
    `id` BIGINT NOT NULL COMMENT '主键（雪花ID）',
    `order_id` BIGINT NOT NULL COMMENT '订单ID',
    `goods_id` BIGINT NOT NULL COMMENT '商品ID',
    `goods_name` VARCHAR(64) NOT NULL COMMENT '商品名快照',
    `price` DECIMAL(10,2) NOT NULL COMMENT '单价快照',
    `quantity` INT NOT NULL COMMENT '数量',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    KEY idx_order (order_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '订单明细';

DROP TABLE IF EXISTS `t_payment`;
CREATE TABLE `t_payment` (
    `id` BIGINT NOT NULL COMMENT '主键（雪花ID）',
    `pay_no` VARCHAR(32) NOT NULL COMMENT '支付流水号',
    `order_id` BIGINT NOT NULL COMMENT '订单ID',
    `amount` DECIMAL(10,2) NOT NULL COMMENT '支付金额',
    `status` TINYINT NOT NULL COMMENT '状态：1已支付 2已退款',
    `pay_time` DATETIME NULL COMMENT '支付时间',
    `refund_time` DATETIME NULL COMMENT '退款时间',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY uk_order (order_id),
    UNIQUE KEY uk_pay_no (pay_no)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '支付流水（模拟支付）';

DROP TABLE IF EXISTS `t_order_status_log`;
CREATE TABLE `t_order_status_log` (
    `id` BIGINT NOT NULL COMMENT '主键（雪花ID）',
    `order_id` BIGINT NOT NULL COMMENT '订单ID',
    `from_status` TINYINT NULL COMMENT '原状态，创建时为空',
    `to_status` TINYINT NOT NULL COMMENT '新状态',
    `operator_id` BIGINT NULL COMMENT '操作人ID，系统操作为空',
    `operator_role` VARCHAR(16) NOT NULL COMMENT '操作人角色：USER/MERCHANT/RIDER/SYSTEM',
    `remark` VARCHAR(255) NULL COMMENT '备注',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    KEY idx_order (order_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '订单状态流水';

DROP TABLE IF EXISTS `t_mq_consume_log`;
CREATE TABLE `t_mq_consume_log` (
    `id` BIGINT NOT NULL COMMENT '主键（雪花ID）',
    `message_id` VARCHAR(64) NOT NULL COMMENT '消息ID',
    `consumer` VARCHAR(64) NOT NULL COMMENT '消费者标识，如 order-timeout',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY uk_msg_consumer (message_id, consumer)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'MQ 消费记录（消费幂等）';

DROP TABLE IF EXISTS `t_local_message`;
CREATE TABLE `t_local_message` (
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

-- ==================== delivery_rider ====================
USE delivery_rider;

DROP TABLE IF EXISTS `t_rider`;
CREATE TABLE `t_rider` (
    `id` BIGINT NOT NULL COMMENT '主键（雪花ID）',
    `user_id` BIGINT NOT NULL COMMENT '骑手账号ID（t_user.id）',
    `real_name` VARCHAR(32) NOT NULL COMMENT '真实姓名',
    `phone` VARCHAR(20) NOT NULL COMMENT '手机号',
    `work_status` TINYINT NOT NULL DEFAULT 0 COMMENT '工作状态：0离线 1在线（多单模式，手上几单由订单表统计）',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删除 1已删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY uk_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '骑手';

DROP TABLE IF EXISTS `t_mq_consume_log`;
CREATE TABLE `t_mq_consume_log` (
    `id` BIGINT NOT NULL COMMENT '主键（雪花ID）',
    `message_id` VARCHAR(64) NOT NULL COMMENT '消息ID',
    `consumer` VARCHAR(64) NOT NULL COMMENT '消费者标识，如 order-timeout',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY uk_msg_consumer (message_id, consumer)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'MQ 消费记录（消费幂等）';

-- ==================== delivery_dispatch ====================
USE delivery_dispatch;

DROP TABLE IF EXISTS `t_dispatch_task`;
CREATE TABLE `t_dispatch_task` (
    `id` BIGINT NOT NULL COMMENT '主键（雪花ID）',
    `order_id` BIGINT NOT NULL COMMENT '订单ID',
    `merchant_id` BIGINT NOT NULL COMMENT '商户ID',
    `merchant_name` VARCHAR(64) NOT NULL COMMENT '商户名称',
    `merchant_address` VARCHAR(255) NOT NULL COMMENT '商户地址',
    `merchant_lng` DECIMAL(10,6) NOT NULL COMMENT '商户经度（派单中心点）',
    `merchant_lat` DECIMAL(10,6) NOT NULL COMMENT '商户纬度',
    `receiver_address` VARCHAR(255) NOT NULL COMMENT '收货地址',
    `receiver_lng` DECIMAL(10,6) NOT NULL COMMENT '收货经度',
    `receiver_lat` DECIMAL(10,6) NOT NULL COMMENT '收货纬度',
    `delivery_fee` DECIMAL(10,2) NOT NULL COMMENT '配送费',
    `status` TINYINT NOT NULL COMMENT '派单状态：10等待抢单 20已被抢 30超时未被抢 90已取消',
    `rider_id` BIGINT NULL COMMENT '抢到的骑手ID',
    `radius` INT NOT NULL COMMENT '当前搜索半径（米）',
    `round` INT NOT NULL DEFAULT 1 COMMENT '第几轮派单',
    `grab_time` DATETIME NULL COMMENT '抢单时间',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY uk_order (order_id),
    KEY idx_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '派单任务';

DROP TABLE IF EXISTS `t_dispatch_notify`;
CREATE TABLE `t_dispatch_notify` (
    `id` BIGINT NOT NULL COMMENT '主键（雪花ID）',
    `task_id` BIGINT NOT NULL COMMENT '派单任务ID',
    `order_id` BIGINT NOT NULL COMMENT '订单ID',
    `rider_id` BIGINT NOT NULL COMMENT '骑手ID',
    `round` INT NOT NULL COMMENT '推送轮次',
    `distance` INT NOT NULL COMMENT '推送时骑手到商户的距离（米）',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY uk_task_rider_round (task_id, rider_id, round),
    KEY idx_rider (rider_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '派单推送记录';

DROP TABLE IF EXISTS `t_mq_consume_log`;
CREATE TABLE `t_mq_consume_log` (
    `id` BIGINT NOT NULL COMMENT '主键（雪花ID）',
    `message_id` VARCHAR(64) NOT NULL COMMENT '消息ID',
    `consumer` VARCHAR(64) NOT NULL COMMENT '消费者标识，如 order-timeout',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY uk_msg_consumer (message_id, consumer)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'MQ 消费记录（消费幂等）';

-- 派单的延迟消息也走本地消息表（接口文档 5.0）
DROP TABLE IF EXISTS `t_local_message`;
CREATE TABLE `t_local_message` (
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
