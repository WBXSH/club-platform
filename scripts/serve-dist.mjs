#!/usr/bin/env node
/**
 * 本地静态服务器：托管 frontend/dist 并把 /api 反代到后端 8080。
 * 作用等价于生产环境的 Nginx（SPA 回落 + /api 反代），
 * 用于在没有 Docker 的机器上做前端端到端验证。
 *
 * 用法：node scripts/serve-dist.mjs [port] [backendPort]
 */
import http from 'node:http'
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const PORT = Number(process.argv[2] || 4173)
const BACKEND_PORT = Number(process.argv[3] || 8080)

const root = path.join(path.dirname(fileURLToPath(import.meta.url)), '..', 'frontend', 'dist')

const MIME = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.ico': 'image/x-icon',
  '.woff2': 'font/woff2',
  '.ttf': 'font/ttf'
}

function proxy(req, res) {
  const options = {
    hostname: '127.0.0.1',
    port: BACKEND_PORT,
    path: req.url,
    method: req.method,
    headers: { ...req.headers, host: `127.0.0.1:${BACKEND_PORT}` }
  }
  const upstream = http.request(options, (upstreamRes) => {
    res.writeHead(upstreamRes.statusCode || 502, upstreamRes.headers)
    upstreamRes.pipe(res)
  })
  upstream.on('error', (err) => {
    res.writeHead(502, { 'Content-Type': 'application/json; charset=utf-8' })
    res.end(JSON.stringify({ code: 502, message: '后端不可达: ' + err.message }))
  })
  req.pipe(upstream)
}

const server = http.createServer((req, res) => {
  if (req.url.startsWith('/api/')) {
    proxy(req, res)
    return
  }

  const urlPath = decodeURIComponent(req.url.split('?')[0])
  let filePath = path.join(root, urlPath === '/' ? 'index.html' : urlPath)

  // 防目录穿越
  if (!filePath.startsWith(root)) {
    res.writeHead(403)
    res.end('forbidden')
    return
  }

  if (!fs.existsSync(filePath) || fs.statSync(filePath).isDirectory()) {
    // SPA 回落：任意前端路由都返回 index.html，刷新不 404
    filePath = path.join(root, 'index.html')
  }

  const ext = path.extname(filePath).toLowerCase()
  res.writeHead(200, { 'Content-Type': MIME[ext] || 'application/octet-stream' })
  fs.createReadStream(filePath).pipe(res)
})

server.listen(PORT, '0.0.0.0', () => {
  console.log(`[g01] 静态服务器已启动: http://127.0.0.1:${PORT}`)
  console.log(`[g01] 静态目录: ${root}`)
  console.log(`[g01] /api 反代到: http://127.0.0.1:${BACKEND_PORT}`)
})
