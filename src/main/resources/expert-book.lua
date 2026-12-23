-- 检查Redis数据类型，避免写到一半才因错误类型失败。Lua运行错误不会自动回滚。
local types={'string','hash','stream','hash','hash'}
for i=1,5 do local t=redis.call('TYPE',KEYS[i]).ok;if t~='none' and t~=types[i] then return 9 end end
if redis.call('EXISTS',KEYS[1])==0 or redis.call('EXISTS',KEYS[5])==0 then return 4 end
local now=tonumber(redis.call('TIME')[1]);local opens=tonumber(redis.call('HGET',KEYS[5],'opens') or '0');local closes=tonumber(redis.call('HGET',KEYS[5],'closes') or '0')
if now<opens then return 3 end;if now>=closes then return 5 end
if redis.call('HEXISTS',KEYS[2],ARGV[2])==1 then return 2 end
if tonumber(redis.call('GET',KEYS[1]))<=0 then return 1 end
redis.call('XADD',KEYS[3],'*','id',ARGV[1],'petId',ARGV[2],'userId',ARGV[3],'scheduleId',ARGV[4],'reason',ARGV[5])
redis.call('DECR',KEYS[1]);redis.call('HSET',KEYS[2],ARGV[2],ARGV[1]);redis.call('HSET',KEYS[4],'userId',ARGV[3],'status','PENDING');return 0
