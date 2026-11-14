-- 抢到了但建单失败（地址无效、商户打烊）：把名额还回去，允许这个人重抢
-- KEYS: 1 商品 Hash  2 已抢用户 Set  3 待发消息 Hash  4 失败原因
-- ARGV: 1 userId  2 orderId  3 失败原因  4 失败原因保留秒数
-- 返回: 1 已归还  0 这条消息处理过了

-- HDEL 兼做幂等：同一条消息重复投递时删不到，不会多还库存
if redis.call('HDEL', KEYS[3], ARGV[2]) == 0 then
    return 0
end
if redis.call('EXISTS', KEYS[1]) == 1 then
    redis.call('HINCRBY', KEYS[1], 'stock', 1)
end
redis.call('SREM', KEYS[2], ARGV[1])
redis.call('SET', KEYS[4], ARGV[3], 'EX', tonumber(ARGV[4]))
return 1
