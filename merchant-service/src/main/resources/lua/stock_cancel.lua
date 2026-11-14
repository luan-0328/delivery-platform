-- 库存预扣 Cancel（接口文档 6.2.4、开发文档 11.5）：订单没建成，把 Try 扣的还回去
-- KEYS: 1 商户库存 Hash  2 在途 Hash stock:pending  3 事务状态 stock:tx:{orderId}
-- ARGV: 1 orderId  2 事务状态保留秒数  3.. goodsId, quantity 成对出现
-- 返回: 1  这次还了库存
--       0  不用还：Cancel 过了（重复 Cancel），或者 Try 根本没执行过（空回滚）
--       -1 不能还：Try 过、在途记录已经被 Confirm 删掉了，说明订单其实建成了（调用方判断错了，打日志排查）
--
-- HDEL 兼做并发控制：调用方和定时任务可能同时来 Cancel，只有删到在途记录的那一个会真的加库存

local state = redis.call('GET', KEYS[3])
if state == 'C' then
    return 0
end

if redis.call('HDEL', KEYS[2], ARGV[1]) == 1 then
    for i = 3, #ARGV, 2 do
        -- field 不在（Redis 数据丢了）就不加，之后从 MySQL 加载
        if redis.call('HEXISTS', KEYS[1], ARGV[i]) == 1 then
            redis.call('HINCRBY', KEYS[1], ARGV[i], tonumber(ARGV[i + 1]))
        end
    end
    redis.call('SET', KEYS[3], 'C', 'EX', tonumber(ARGV[2]))
    return 1
end

if state == 'T' then
    -- Try 过但在途记录没了：已经 Confirm，不能再还
    return -1
end

-- 空回滚：Try 还没执行（可能还在路上）。什么都不用还，但要留下 C，迟到的 Try 看到它就不会再扣（防悬挂）
redis.call('SET', KEYS[3], 'C', 'EX', tonumber(ARGV[2]))
return 0
