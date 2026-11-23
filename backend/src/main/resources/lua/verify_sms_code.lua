-- 校验短信验证码并原子累计失败次数。
-- 为什么放在 Lua 里：GET 校验与 INCR 计数分两步时，并发请求可能同时读到
-- 旧计数，从而绕过「最多错误 N 次」的限制；Lua 在 Redis 内串行执行，天然避免竞争。
-- KEYS[1] 验证码键（值为本次下发的验证码）
-- KEYS[2] 失败计数键
-- ARGV[1] 用户输入的验证码
-- ARGV[2] 失败计数键的 TTL（秒）
-- ARGV[3] 最大尝试次数
-- 返回：-2 已锁定 / -1 验证码不存在或已过期 / 0 校验通过 / >0 失败后的累计次数
local saved = redis.call('GET', KEYS[1])
if not saved then
  return -1
end

local fails = tonumber(redis.call('GET', KEYS[2]) or '0')
local maxAttempts = tonumber(ARGV[3])
if fails >= maxAttempts then
  return -2
end

if saved == ARGV[1] then
  return 0
end

local n = redis.call('INCR', KEYS[2])
if n == 1 or redis.call('TTL', KEYS[2]) < 0 then
  redis.call('EXPIRE', KEYS[2], ARGV[2])
end
return n
