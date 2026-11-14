-- 抢购：判时间 + 判重 + 扣库存 + 写待发消息。Redis 单线程执行脚本，整段是原子的，不需要加锁
-- KEYS: 1 商品 Hash  2 已抢用户 Set  3 待发消息 Hash  4 失败原因
-- ARGV: 1 userId  2 orderId  3 待发消息 JSON
-- 返回: 0 成功  1 抢光  2 已抢过  3 未开始  4 已结束  5 商品不存在

if redis.call('EXISTS', KEYS[1]) == 0 then
    return 5
end

-- 用 Redis 的时钟，多个 order-service 实例之间时间才一致
local t = redis.call('TIME')
local now = tonumber(t[1]) * 1000 + math.floor(tonumber(t[2]) / 1000)
local endTime = tonumber(redis.call('HGET', KEYS[1], 'end'))
if now < tonumber(redis.call('HGET', KEYS[1], 'start')) then
    return 3
end
if now >= endTime then
    return 4
end

if redis.call('SISMEMBER', KEYS[2], ARGV[1]) == 1 then
    return 2
end
if tonumber(redis.call('HGET', KEYS[1], 'stock')) <= 0 then
    return 1
end

redis.call('HINCRBY', KEYS[1], 'stock', -1)
redis.call('SADD', KEYS[2], ARGV[1])
-- 活动结束一天后自动清理，留时间给取消回补和对账
redis.call('EXPIREAT', KEYS[2], math.floor(endTime / 1000) + 86400)
-- 扣库存和"待发消息"原子写入：服务在发 MQ 之前挂掉，定时任务也能从这里补发
redis.call('HSET', KEYS[3], ARGV[2], ARGV[3])
-- 地址无效失败后重抢的用户，清掉上一次的失败原因
redis.call('DEL', KEYS[4])
return 0
