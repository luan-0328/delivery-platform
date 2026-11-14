-- 订单取消后把预扣的库存加回 Redis（接口文档 7.5）
-- KEYS: 1 商户库存 Hash stock:merchant:{merchantId}  2 回补标记 stock:restored:{orderId}
-- ARGV: 1 标记保留秒数  2.. goodsId, quantity 成对出现
-- 返回: 1 已回补  0 这个订单回补过了
--
-- 标记和加库存在同一段脚本里，要么都做要么都没做：回补消息重复投递时，第二次 SET NX 失败，不会多加

if not redis.call('SET', KEYS[2], '1', 'NX', 'EX', tonumber(ARGV[1])) then
    return 0
end
for i = 2, #ARGV, 2 do
    -- field 不存在（Redis 数据丢了、还没重新加载）就不加：MySQL 已经回补过，之后从 MySQL 加载时自然包含这次回补
    if redis.call('HEXISTS', KEYS[1], ARGV[i]) == 1 then
        redis.call('HINCRBY', KEYS[1], ARGV[i], tonumber(ARGV[i + 1]))
    end
end
return 1
