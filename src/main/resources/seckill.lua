-- 单机 Redis / Sentinel：库存、去重、Stream 入队在同一个 Lua 中完成。
-- 不支持跨槽 Redis Cluster；运行指南说明部署边界。
if redis.call('SISMEMBER',KEYS[2],ARGV[2])==1 then return 2 end
local stock=tonumber(redis.call('GET',KEYS[1]) or '0')
if stock<=0 then return 1 end
-- 先检查 Stream 类型，避免 XADD 类型错误发生在扣库存之后（Lua 不提供回滚）。
local t=redis.call('TYPE',KEYS[3]).ok
if t~='none' and t~='stream' then return redis.error_reply('order stream has wrong type') end
redis.call('XADD',KEYS[3],'*','voucherId',ARGV[1],'userId',ARGV[2],'id',ARGV[3])
redis.call('DECR',KEYS[1])
redis.call('SADD',KEYS[2],ARGV[2])
redis.call('HSET',KEYS[4],'userId',ARGV[2],'status','PENDING')
return 0
