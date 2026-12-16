#!/usr/bin/env node
/**
 * 密码重置链路安全验证（开发/验收环境专用，28 项断言）
 *
 * 覆盖：正确码重置、旧 token 失效、新旧密码登录、错误次数上限、重新发码解锁、
 *       20 并发错误请求计数封顶、无 TTL 脏键修复、IP 维度限流。
 *
 * 运行前提：
 *   - 后端 http://127.0.0.1:8080（dev profile，SMS_PROVIDER=log，SMS_DEBUG=true）
 *   - Redis 127.0.0.1:6379
 *   - 数据库为 seed 数据（脚本会临时改 student01 密码，结束时恢复为 123456）
 *
 * 用法：node scripts/verify-password-reset.mjs
 * 注意：脚本会直连 Redis 检查/清理测试键，不要对生产环境运行。
 */
import net from 'node:net'

const BASE = 'http://127.0.0.1:8080'
const results = []
const check = (name, ok, extra = '') => {
  results.push({ name, ok })
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${name}${extra ? ' | ' + extra : ''}`)
}

async function api(path, body, { ip, token, method = 'POST' } = {}) {
  const headers = { 'Content-Type': 'application/json' }
  if (ip) headers['X-Real-IP'] = ip
  if (token) headers.Authorization = `Bearer ${token}`
  const resp = await fetch(BASE + path, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body)
  })
  return resp.json()
}

function parseResp(buf) {
  if (!buf.length) return null
  const head = buf[0]
  const eol = buf.indexOf('\r\n')
  if (eol < 0) return null
  if (head === ':') return { value: parseInt(buf.slice(1, eol), 10), len: eol + 2 }
  if (head === '+' || head === '-') return { value: buf.slice(1, eol), len: eol + 2 }
  if (head === '$') {
    const n = parseInt(buf.slice(1, eol), 10)
    if (n < 0) return { value: null, len: eol + 2 }
    if (buf.length < eol + 2 + n + 2) return null
    return { value: buf.slice(eol + 2, eol + 2 + n), len: eol + 2 + n + 2 }
  }
  return null
}

function redis(...args) {
  return new Promise((resolve, reject) => {
    const sock = net.createConnection({ host: '127.0.0.1', port: 6379 })
    let buf = ''
    sock.setTimeout(3000)
    sock.on('connect', () => {
      const payload = '*' + args.length + '\r\n' +
        args.map(a => '$' + Buffer.byteLength(String(a)) + '\r\n' + a + '\r\n').join('')
      sock.write(payload)
    })
    sock.on('data', d => {
      buf += d.toString()
      const parsed = parseResp(buf)
      if (parsed) { sock.end(); resolve(parsed.value) }
    })
    sock.on('timeout', () => { sock.destroy(); reject(new Error('redis timeout')) })
    sock.on('error', reject)
  })
}
const redisInt = async (...args) => Number(await redis(...args))
const redisStr = async (...args) => redis(...args)
const redisDel = async (...keys) => redis('DEL', ...keys)

const CODE = k => `club-platform:sms:reset:code:${k}`
const FAIL = k => `club-platform:sms:reset:fail:${k}`
const LIMIT = k => `club-platform:sms:reset:limit:${k}`
const IP = k => `club-platform:sms:reset:ip:${k}`

const login = (username, password) => api('/api/auth/login', { username, password })
const me = token => api('/api/auth/me', undefined, { token, method: 'GET' })
const send = (username, phone, ip) => api('/api/auth/sms/send', { username, phone }, { ip })
const reset = (username, phone, code, newPassword) =>
  api('/api/auth/password/reset', { username, phone, code, newPassword })

/** 任意 6 位码，且不等于正确码 */
const wrongCode = good => (good === '000000' ? '111111' : '000000')

async function restoreStudent01() {
  await redisDel(LIMIT('student01'), FAIL('student01'))
  const s = await send('student01', '13800000001', '10.10.9.9')
  if (s.code !== 200) throw new Error('恢复密码时发码失败: ' + s.message)
  const r = await reset('student01', '13800000001', s.data.devCode, '123456')
  if (r.code !== 200) throw new Error('恢复密码失败: ' + r.message)
}

let tokenNew = null
try {
  console.log('=== 1. 正确码重置 + 旧 token 失效 ===')
  const oldLogin = await login('student01', '123456')
  check('student01 原密码登录', oldLogin.code === 200, oldLogin.message)
  const tokenOld = oldLogin.data.token

  const s1 = await send('student01', '13800000001', '10.10.1.1')
  check('发送验证码', s1.code === 200 && /^\d{6}$/.test(s1.data.devCode || ''), `devCode=${s1.data?.devCode}`)
  const good1 = s1.data.devCode

  const w1 = await reset('student01', '13800000001', wrongCode(good1), 'Rev1ew@123')
  check('错误验证码提示剩余次数', w1.code === 40001 && /还可尝试 4 次/.test(w1.message), w1.message)

  const ttl = await redisInt('TTL', FAIL('student01'))
  check('失败计数键带 TTL（非永久）', ttl > 0 && ttl <= 300, `ttl=${ttl}`)

  const r1 = await reset('student01', '13800000001', good1, 'Rev1ew@123')
  check('正确验证码重置成功', r1.code === 200, r1.message)

  const oldMe = await me(tokenOld)
  check('旧 token 立即失效', oldMe.code === 40100 && /密码已重置/.test(oldMe.message), oldMe.message)

  const oldPwd = await login('student01', '123456')
  check('旧密码不能再登录', oldPwd.code === 40100, oldPwd.message)
  const newPwd = await login('student01', 'Rev1ew@123')
  check('新密码可以登录', newPwd.code === 200, newPwd.message)
  tokenNew = newPwd.data?.token
  const newMe = await me(tokenNew)
  check('新 token 可正常访问', newMe.code === 200, newMe.message)

  console.log('\n=== 2. 错误次数上限与重新发码解锁 ===')
  await redisDel(LIMIT('student03'), FAIL('student03'))
  const s3 = await send('student03', '13800000003', '10.10.2.1')
  check('student03 发码', s3.code === 200, s3.message)
  const good3 = s3.data.devCode
  const expected = ['还可尝试 4 次', '还可尝试 3 次', '还可尝试 2 次', '还可尝试 1 次', '还可尝试 0 次']
  for (let i = 0; i < 5; i++) {
    const r = await reset('student03', '13800000003', wrongCode(good3), 'Abc123456')
    check(`第 ${i + 1} 次错误提示`, r.code === 40001 && r.message.includes(expected[i]), r.message)
  }
  const locked = await reset('student03', '13800000003', good3, 'Abc123456')
  check('超过 5 次后正确码也被锁定', locked.code === 40001 && /次数过多/.test(locked.message), locked.message)

  await redisDel(LIMIT('student03'))
  const s3b = await send('student03', '13800000003', '10.10.2.1')
  check('重新发码成功（清除锁定）', s3b.code === 200, s3b.message)
  const after = await reset('student03', '13800000003', wrongCode(s3b.data.devCode), 'Abc123456')
  check('重新发码后错误计数从 1 开始', after.code === 40001 && /还可尝试 4 次/.test(after.message), after.message)

  console.log('\n=== 3. 并发错误请求不会突破 5 次上限 ===')
  await redisDel(LIMIT('student04'), FAIL('student04'), CODE('student04'))
  const s4 = await send('student04', '13800000004', '10.10.4.1')
  check('student04 发码', s4.code === 200, s4.message)
  const good4 = s4.data.devCode
  const burst = await Promise.all(Array.from({ length: 20 }, () =>
    reset('student04', '13800000004', wrongCode(good4), 'Abc123456')))
  const failCount = Number(await redisStr('GET', FAIL('student04')))
  check('并发 20 次后失败计数封顶 5', failCount === 5, `count=${failCount}`)
  check('并发请求均被拒绝', burst.every(r => r.code === 40001), `codes=${[...new Set(burst.map(r => r.code))].join(',')}`)

  console.log('\n=== 4. 历史无 TTL 脏键会被补上过期时间 ===')
  await redis('SET', FAIL('student05'), '4')
  const ttlBefore = await redisInt('TTL', FAIL('student05'))
  await redisDel(CODE('student05'))
  await redis('SET', CODE('student05'), '654321', 'EX', '300')
  const dirty = await reset('student05', '13800000005', '000000', 'Abc123456')
  const ttlAfter = await redisInt('TTL', FAIL('student05'))
  check('脏键原来没有 TTL', ttlBefore === -1, `ttl=${ttlBefore}`)
  check('触发 INCR 后补上 TTL', dirty.code === 40001 && ttlAfter > 0 && ttlAfter <= 300, `ttl=${ttlAfter}`)

  console.log('\n=== 5. IP 维度限流 ===')
  const ip = '10.10.3.1'
  const sends = [
    ['student02', '13800000002'],
    ['student04', '13800000004'],
    ['student05', '13800000005'],
    ['student06', '13800000006'],
    ['student03', '13800000003']
  ]
  const firstFive = []
  for (const [u, p] of sends) firstFive.push(await send(u, p, ip))
  check('同一 IP 前 5 次未被限流', firstFive.every(r => !/频繁/.test(r.message)),
    firstFive.map(r => r.code).join(','))
  const sixth = await send('student02', '13800000002', ip)
  check('同一 IP 第 6 次被限流', sixth.code === 40001 && /频繁/.test(sixth.message), sixth.message)
  const otherIp = await send('student02', '13800000002', '10.10.3.2')
  check('换 IP 不受影响', !/频繁/.test(otherIp.message), otherIp.message)

  console.log('\n=== 6. 恢复 student01 演示密码 ===')
} catch (e) {
  check('脚本执行未抛异常', false, e.message)
  console.error(e)
} finally {
  try {
    await restoreStudent01()
    const restored = await login('student01', '123456')
    check('student01 密码已恢复为 123456', restored.code === 200, restored.message)
    const newTokenDead = tokenNew ? await me(tokenNew) : { code: 0 }
    check('再次重置后上一 token 失效', newTokenDead.code === 40100, newTokenDead.message)
  } catch (e) {
    check('恢复 student01 密码', false, e.message)
  }
  await redisDel(
    CODE('student03'), FAIL('student03'), LIMIT('student03'),
    CODE('student04'), FAIL('student04'), LIMIT('student04'),
    CODE('student05'), FAIL('student05'), LIMIT('student05'),
    CODE('student02'), FAIL('student02'), LIMIT('student02'),
    CODE('student06'), FAIL('student06'), LIMIT('student06'),
    IP('10.10.1.1'), IP('10.10.2.1'), IP('10.10.3.1'), IP('10.10.3.2'),
    IP('10.10.4.1'), IP('10.10.9.9')
  )
}

const passed = results.filter(r => r.ok).length
console.log(`\n=== 结果 ${passed}/${results.length} ===`)
process.exit(passed === results.length ? 0 : 1)
