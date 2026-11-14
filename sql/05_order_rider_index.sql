-- 增量脚本：已经执行过 02_schema.sql 的库，单独执行这一个文件即可（02 里已经改成了 idx_rider_status）
--
-- 多单模式下，order-service 抢单时要数骑手手上的单（接口文档 6.3.1）：
--   SELECT COUNT(*) FROM t_order WHERE rider_id = ? AND status IN (40, 50) AND deleted = 0
-- 只有 idx_rider (rider_id) 时，会把这个骑手的所有历史订单都回表一遍再过滤 status，送的单越多越慢；
-- 联合索引 (rider_id, status) 能直接定位到"手上的那几单"，耗时和历史单量无关。
-- 最左列还是 rider_id，3.9 骑手订单列表只按 rider_id 查也能用上，所以原来的 idx_rider 可以删掉。
--
-- 验证：EXPLAIN 上面那条 SQL，key 应该是 idx_rider_status，type 是 range
USE delivery_order;

ALTER TABLE `t_order`
    DROP INDEX idx_rider,
    ADD INDEX idx_rider_status (rider_id, status);
