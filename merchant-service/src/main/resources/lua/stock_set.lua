-- 商户把库存改成一个新值（接口文档 2.9 / 2.10）
-- KEYS: 1 商户库存 Hash
-- ARGV: 1 goodsId  2 新库存
-- 返回: 修改前的库存；-1 表示这个商品还没加载进 Redis（调用方要先加载）
--
-- "读旧值 + 写新值"必须原子：中间如果插进来一笔下单预扣，算出来的差值就错了，MySQL 会和 Redis 对不上

local old = redis.call('HGET', KEYS[1], ARGV[1])
if not old then
    return -1
end
redis.call('HSET', KEYS[1], ARGV[1], ARGV[2])
return tonumber(old)
