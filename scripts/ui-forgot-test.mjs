#!/usr/bin/env node
/**
 * 忘记密码（手机号 + 短信验证码）端到端测试
 *
 * 覆盖：登录页入口 → 找回密码页 → 获取验证码（开发模式回传）→ 60 秒节流 →
 *       错误验证码提示 → 正确验证码重置 → 新密码登录成功 / 旧密码失败
 *
 * 用法：node scripts/ui-forgot-test.mjs [baseUrl]
 * 产物：docs/screenshots/24-forgot-password.png
 *
 * 说明：脚本会先通过接口注册一个临时学生账号（手机号 13800009999），
 * 跑完后可用 scripts/cleanup-test-user.sh 清理（前缀 pw）。
 */
import { createRequire } from 'node:module'
import { mkdirSync } from 'node:fs'

const requireFromFrontend = createRequire(new URL('../frontend/package.json', import.meta.url))
const { chromium } = requireFromFrontend('playwright-core')

const BASE = process.argv[2] || 'http://127.0.0.1:4173'
const EDGE = 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe'

mkdirSync('docs/screenshots', { recursive: true })

const results = []
const consoleErrors = []
const check = (name, ok, extra) => {
  results.push({ name, ok, extra: extra || '' })
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${name}${extra ? ' | ' + extra : ''}`)
}

/** 页面上可能同时存在多条 toast，用 allInnerTexts 拼接，避免 strict mode 抛错 */
async function toastText(page) {
  const arr = await page.locator('.el-message').allInnerTexts().catch(() => [])
  return arr.join(' | ')
}

const stamp = Date.now().toString().slice(-6)
const user = {
  username: `pw${stamp}`,
  phone: '13800009999',
  oldPassword: 'old123456',
  newPassword: 'new654321'
}

// 先建一个干净的测试账号（走公开注册接口）
const regResp = await fetch(`${BASE}/api/auth/register`, {
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({
    username: user.username,
    password: user.oldPassword,
    realName: '忘记密码测试',
    studentNo: `S${stamp}`,
    clubId: 1,
    phone: user.phone
  })
})
const regJson = await regResp.json()
console.log('=== 忘记密码端到端测试 ===')
console.log('测试账号:', user.username, ' 注册:', regJson.code === 200 ? 'OK' : regJson.message)
console.log('')

const browser = await chromium.launch({ executablePath: EDGE, headless: true })
const page = await (await browser.newContext({ viewport: { width: 1366, height: 900 } })).newPage()
page.on('console', (m) => m.type() === 'error' && consoleErrors.push(m.text()))
page.on('pageerror', (e) => consoleErrors.push('pageerror: ' + e.message))

// ---------- 1. 登录页入口 ----------
await page.goto(`${BASE}/login`, { waitUntil: 'networkidle' })
await page.click('.options .el-link')
await page.waitForURL('**/forgot', { timeout: 15000 })
check('登录页「忘记密码」跳转到 /forgot', page.url().includes('/forgot'))

// ---------- 2. 未填就点获取验证码 ----------
await page.click('button:has-text("获取验证码")')
await page.waitForTimeout(600)
check('未填用户名/手机号时拦截', (await page.locator('.el-form-item__error').count()) >= 2,
  `错误提示 ${await page.locator('.el-form-item__error').count()} 条`)

// ---------- 3. 获取验证码（开发模式回传） ----------
await page.fill('input[placeholder="注册时的登录名"]', user.username)
await page.fill('input[placeholder="注册时绑定的手机号"]', user.phone)
await page.click('button:has-text("获取验证码")')
await page.waitForTimeout(1500)
const devTip = await page.locator('.dev-tip').innerText().catch(() => '')
check('开发模式显示验证码', /验证码\s*\d{6}/.test(devTip), devTip.replace(/\n/g, ' ').substring(0, 50))
const code = (devTip.match(/(\d{6})/) || [])[1] || ''
check('验证码自动填入', (await page.inputValue('input[placeholder="6 位数字"]')) === code, `code=${code}`)
check('获取后进入 60 秒倒计时', /秒后重发/.test(await page.locator('.code-btn').innerText()))

await page.screenshot({ path: 'docs/screenshots/24-forgot-password.png' })
console.log('     截图: docs/screenshots/24-forgot-password.png')

// ---------- 4. 错误验证码 ----------
await page.fill('input[placeholder="6 位数字"]', '000000')
await page.fill('input[placeholder="6-32 位"]', user.newPassword)
await page.fill('input[placeholder="再次输入新密码"]', user.newPassword)
await page.click('button:has-text("重置密码")')
await page.waitForTimeout(1500)
const errMsg = await toastText(page)
check('错误验证码被拒', errMsg.includes('验证码错误'), errMsg.replace(/\n/g, ' ').substring(0, 40))
check('错误后仍停留在找回密码页', page.url().includes('/forgot'))

// ---------- 5. 正确验证码重置 ----------
await page.fill('input[placeholder="6 位数字"]', code)
await page.click('button:has-text("重置密码")')
await page.waitForTimeout(1800)
const okBox = await page.locator('.el-message-box').innerText().catch(() => '')
check('重置成功弹窗', okBox.includes('密码已重置'), okBox.replace(/\n/g, ' ').substring(0, 40))
await page.click('.el-message-box__btns button')
await page.waitForURL('**/login**', { timeout: 15000 })
check('返回登录页并预填用户名', (await page.inputValue('input[placeholder="用户名"]')) === user.username)

// ---------- 6. 新密码登录 ----------
await page.fill('input[placeholder="密码"]', user.newPassword)
await page.click('button:has-text("登 录")')
await page.waitForURL('**/dashboard', { timeout: 20000 })
check('新密码登录成功', page.url().includes('/dashboard'))

// ---------- 7. 旧密码失效 ----------
await page.evaluate(() => {
  localStorage.clear()
  sessionStorage.clear()
})
await page.goto(`${BASE}/login`, { waitUntil: 'networkidle' })
await page.fill('input[placeholder="用户名"]', user.username)
await page.fill('input[placeholder="密码"]', user.oldPassword)
await page.click('button:has-text("登 录")')
await page.waitForTimeout(1500)
const oldPwdMsg = await toastText(page)
check('旧密码已失效', oldPwdMsg.includes('用户名或密码错误'), oldPwdMsg.replace(/\n/g, ' ').substring(0, 30))

await browser.close()

const passed = results.filter((r) => r.ok).length
console.log('')
console.log(`=== 汇总：${passed}/${results.length} 通过 ===`)
if (consoleErrors.length) {
  console.log(`控制台错误 ${consoleErrors.length} 条：`)
  consoleErrors.slice(0, 6).forEach((e) => console.log('  - ' + e))
} else {
  console.log('控制台无错误')
}
if (passed !== results.length) {
  results.filter((r) => !r.ok).forEach((f) => console.log(`  失败项: ${f.name} ${f.extra}`))
  process.exitCode = 1
}
console.log('')
console.log(`测试账号：${user.username}（可用 scripts/cleanup-test-user.sh 清理）`)
