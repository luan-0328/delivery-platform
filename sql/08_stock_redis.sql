-- 库存改成 Redis 预扣 + MySQL 异步落库（开发文档 11.6，2026-11-10）
-- 表结构不变，只更新注释：t_stock_log 多了 type = 3（商户调整），change_num = 0 表示"只是标记、库存没动"
-- 已有数据库执行一次即可；新库按 00 → 08 顺序执行

USE delivery_merchant;

ALTER TABLE `t_stock_log`
    MODIFY `order_id` BIGINT NOT NULL COMMENT '订单ID；商户调整（type=3）时是这次调整自己的雪花ID',
    MODIFY `change_num` INT NOT NULL COMMENT '变更数量：负数扣减 正数回补/调增；0 表示只是标记、库存没动（缺货、空回滚）',
    MODIFY `type` TINYINT NOT NULL COMMENT '类型：1扣减（落库） 2回补 3商户调整',
    COMMENT = '库存变更流水（落库、回补的幂等依据）';

ALTER TABLE `t_goods`
    MODIFY `stock` INT NOT NULL DEFAULT 0 COMMENT '库存（异步跟随 Redis stock:merchant:{merchantId}，以 Redis 为准）';
