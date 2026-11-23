-- 计数并保证 TTL：只在计数为 1 或 TTL 丢失时设置过期。
-- 说明：INCR 与 EXPIRE 分两条命令时，并发下只有首个线程会设 TTL，
-- 后续 INCR 不会再补，计数键可能永不过期、把用户永久锁定。
-- KEYS[1] 计数键
-- ARGV[1] 过期秒数
local c = redis.call('INCR', KEYS[1])
if c == 1 or redis.call('TTL', KEYS[1]) < 0 then
  redis.call('EXPIRE', KEYS[1], ARGV[1])
end
return c
