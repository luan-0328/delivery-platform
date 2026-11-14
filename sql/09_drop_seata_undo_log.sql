-- 2026-11-11：项目不再使用 Seata（下单改成 Redis 预扣 + 本地事务 + MQ，开发文档 11.5），删掉 AT 模式的回滚日志表
-- 已有数据库执行一次即可；新库不再需要 01_seata_undo_log.sql（已删除）

DROP TABLE IF EXISTS delivery_merchant.undo_log;
DROP TABLE IF EXISTS delivery_order.undo_log;
