-- 库存预扣 Try（接口文档 6.2.3、开发文档 11.5）：判断所有商品都够 → 全部扣减 → 写在途记录 + 事务状态，整段原子执行
-- KEYS: 1 商户库存 Hash stock:merchant:{merchantId}  2 在途 Hash stock:pending  3 事务状态 stock:tx:{orderId}
-- ARGV: 1 orderId  2 在途记录 JSON  3 事务状态保留秒数  4.. goodsId, quantity 成对出现
-- 返回: 0        成功（包括同一个 orderId 第二次 Try：幂等，直接返回成功，不再扣）
--       i > 0    第 i 个商品库存不足（i 从 1 开始，和请求里 items 的顺序一致）
--       i < 0    第 -i 个商品的库存还没加载进 Redis（正常不会出现：Java 里刚加载过）
--       -1000000 这笔已经 Cancel 过了，拒绝执行（防悬挂）
--
-- 先全部判断、再全部扣：判断到一半发现不够就直接返回，前面的商品一件都没扣，不需要回滚

local state = redis.call('GET', KEYS[3])
if state == 'C' then
    -- 防悬挂：调用方等超时、已经 Cancel 了，这个 Try 才到。再扣就没人来还了
    return -1000000
end
if state == 'T' then
    -- 幂等：同一个订单已经 Try 过（网络重试、重复请求）
    return 0
end

local n = (#ARGV - 3) / 2
for i = 1, n do
    local stock = redis.call('HGET', KEYS[1], ARGV[2 + 2 * i])
    if not stock then
        return -i
    end
    if tonumber(stock) < tonumber(ARGV[3 + 2 * i]) then
        return i
    end
end
for i = 1, n do
    redis.call('HINCRBY', KEYS[1], ARGV[2 + 2 * i], -tonumber(ARGV[3 + 2 * i]))
end
-- 扣库存、在途记录、事务状态原子写入：调用方在 Confirm / Cancel 之前挂掉，定时任务也能从在途记录里找到这笔预扣
redis.call('HSET', KEYS[2], ARGV[1], ARGV[2])
redis.call('SET', KEYS[3], 'T', 'EX', tonumber(ARGV[3]))
return 0
