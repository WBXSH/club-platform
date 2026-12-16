#!/usr/bin/env node
/**
 * G01 HPA 压测脚本（CPU 密集型登录 + 业务查询混合）
 *
 * 设计：
 *   - 登录接口会校验 BCrypt，属于本系统最直接的 CPU 消耗路径；
 *   - 登录成功后复用 JWT 调用统计与活动查询，避免只压健康检查。
 *
 * 用法：
 *   node scripts/hpa-load.mjs
 *   DURATION=150 CONCURRENCY=40 node scripts/hpa-load.mjs
 *
 * 默认通过本机 port-forward 访问 Ingress：
 *   kubectl -n ingress-nginx port-forward svc/ingress-nginx-controller 18081:80
 *   node scripts/hpa-load.mjs
 *
 * 环境变量：
 *   TARGET        HTTP 目标，默认 http://127.0.0.1:18081
 *   HOST_HEADER   Ingress 主机名，默认 g01.course.local
 *   DURATION      持续秒数，默认 150
 *   CONCURRENCY   并发 worker 数，默认 40
 *   LOGIN_RATIO   登录请求占比，默认 0.35
 *   QUERY_TOKEN   （可选）直接传入 token，跳过登录
 */
import http from 'node:http'

const TARGET = new URL(process.env.TARGET || 'http://127.0.0.1:18081')
const HOST_HEADER = process.env.HOST_HEADER || 'g01.course.local'
const DURATION = Number(process.env.DURATION || 150)
const CONCURRENCY = Number(process.env.CONCURRENCY || 40)
const LOGIN_RATIO = Number(process.env.LOGIN_RATIO || 0.35)
const SHARED_TOKEN = process.env.QUERY_TOKEN || ''

const agent = new http.Agent({ keepAlive: true, maxSockets: CONCURRENCY * 2 })
const TIMEOUT_MS = 15000

function request(method, path, body, token) {
  return new Promise((resolve) => {
    const payload = body ? JSON.stringify(body) : null
    const req = http.request(
      {
        hostname: TARGET.hostname,
        port: TARGET.port,
        path,
        method,
        agent,
        headers: {
          Host: HOST_HEADER,
          'Content-Type': 'application/json',
          ...(token ? { Authorization: token } : {}),
          ...(payload ? { 'Content-Length': Buffer.byteLength(payload) } : {})
        }
      },
      (res) => {
        let text = ''
        res.on('data', (c) => (text += c))
        res.on('end', () => resolve({ status: res.statusCode, text }))
      }
    )
    req.setTimeout(TIMEOUT_MS, () => req.destroy(new Error('timeout')))
    req.on('error', (e) => resolve({ status: 0, text: e.message }))
    if (payload) req.write(payload)
    req.end()
  })
}

function parseJson(text) {
  try {
    return JSON.parse(text)
  } catch {
    return null
  }
}

const stats = { login: 0, loginOk: 0, query: 0, queryOk: 0, errors: 0 }
let sharedToken = SHARED_TOKEN

async function login() {
  stats.login++
  const r = await request('POST', '/api/auth/login', { username: 'admin01', password: '123456' })
  const j = parseJson(r.text)
  if (r.status === 200 && j?.code === 200) {
    stats.loginOk++
    return `Bearer ${j.data.token}`
  }
  stats.errors++
  return sharedToken || ''
}

async function query(token) {
  stats.query++
  const path = Math.random() < 0.5
    ? '/api/statistics/overview'
    : '/api/activities?pageNum=1&pageSize=20'
  const r = await request('GET', path, null, token)
  const j = parseJson(r.text)
  if (r.status === 200 && j?.code === 200) stats.queryOk++
  else stats.errors++
}

async function worker(endAt) {
  let token = sharedToken
  while (Date.now() < endAt) {
    if (!token || Math.random() < LOGIN_RATIO) {
      token = await login()
      if (!sharedToken) sharedToken = token
    } else {
      await query(token)
    }
  }
}

const started = new Date()
const endAt = Date.now() + DURATION * 1000
console.log(`== G01 HPA 压测开始 ${started.toISOString()} ==`)
console.log(`target=${TARGET.origin} host=${HOST_HEADER} duration=${DURATION}s concurrency=${CONCURRENCY} loginRatio=${LOGIN_RATIO}`)

await Promise.all(Array.from({ length: CONCURRENCY }, () => worker(endAt)))
const elapsed = (Date.now() - started.getTime()) / 1000
const total = stats.login + stats.query
console.log(`== G01 HPA 压测结束 ${new Date().toISOString()} ==`)
console.log(`elapsed=${elapsed.toFixed(1)}s total=${total} rps=${(total / elapsed).toFixed(1)}`)
console.log(`login=${stats.login} ok=${stats.loginOk} query=${stats.query} ok=${stats.queryOk} errors=${stats.errors}`)
console.log('观察：kubectl -n enterprise-g01 get hpa ; kubectl -n enterprise-g01 get pods ; kubectl -n enterprise-g01 top pods')
agent.destroy()
