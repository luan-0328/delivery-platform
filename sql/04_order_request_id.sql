-- 增量脚本：已经执行过 02_schema.sql 的库，单独执行这一个文件即可（02 里已经加了同样的列和索引）
-- 防重复下单的数据库兜底（接口文档 3.1）：Redis 的 SETNX key 只保留 10 秒，过期后同一个 requestId 再提交，
-- 靠 (user_id, request_id) 唯一索引挡住，并用 request_id 查出第一次创建的订单返回。
USE delivery_order;

-- 允许 NULL：已有的历史订单没有 request_id，唯一索引允许多个 NULL，不会冲突。新订单一定会写入
ALTER TABLE `t_order`
    ADD COLUMN `request_id` VARCHAR(64) NULL COMMENT '防重复提交ID（前端进入确认页时生成的 UUID），和 user_id 联合唯一' AFTER `user_id`,
    ADD UNIQUE KEY uk_user_request (user_id, request_id);
