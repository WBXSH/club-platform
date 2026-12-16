#!/usr/bin/env node
/**
 * 注册功能端到端测试（真实浏览器 + 真实后端 + 真实 MySQL/Redis）
 *
 * 用法：node scripts/ui-register-test.mjs [baseUrl]
 * 默认 http://127.0.0.1:4173（scripts/serve-dist.mjs 代理到后端）
 *
 * 覆盖：登录页入口 → 注册页渲染 → 表单校验 → 匿名社团下拉 → 提交注册 →
 *       自动登录进入工作台 → 退出登录后可用新账号再次登录
 * 产物：docs/screenshots/18-register.png、19-register-dashboard.png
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

function check(name, ok, extra) {
  results.push({ name, ok, extra: extra || '' })
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${name}${extra ? ' | ' + extra : ''}`)
}

const stamp = Date.now().toString().slice(-7)
const newUser = {
  username: `reg${stamp}`,
  password: 'abc123456',
  realName: '注册测试',
  studentNo: `S${stamp}`
}

const browser = await chromium.launch({ executablePath: EDGE, headless: true })
const context = await browser.newContext({ viewport: { width: 1366, height: 900 } })
const page = await context.newPage()

page.on('console', (m) => {
  if (m.type() === 'error') consoleErrors.push(m.text())
})
page.on('pageerror', (e) => consoleErrors.push('pageerror: ' + e.message))

console.log('=== G01 注册功能端到端测试 ===')
console.log('时间:', new Date().toISOString().replace('T', ' ').substring(0, 19))
console.log('baseUrl:', BASE)
console.log('测试账号:', newUser.username)
console.log('')

// ---------- 1. 登录页入口 ----------
await page.goto(`${BASE}/login`, { waitUntil: 'networkidle' })
const entryVisible = await page.locator('.register-entry a, .register-entry .el-link').count()
check('登录页有「立即注册」入口', entryVisible > 0)
await page.click('.register-entry .el-link')
await page.waitForURL('**/register', { timeout: 15000 })
check('点击后进入 /register', page.url().includes('/register'))

// ---------- 2. 注册页渲染 & 社团下拉（匿名接口） ----------
await page.waitForSelector('text=学生注册', { timeout: 15000 })
await page.waitForTimeout(500)
check('注册页标题渲染', (await page.locator('text=学生注册').count()) > 0)

await page.click('.el-select')
await page.waitForTimeout(600)
const clubOptions = await page.locator('.el-select-dropdown__item').count()
check('匿名请求社团下拉有数据', clubOptions > 0, `选项数=${clubOptions}`)

// ---------- 3. 表单校验 ----------
await page.keyboard.press('Escape')
await page.click('button:has-text("注 册")')
await page.waitForTimeout(600)
const errorCount = await page.locator('.el-form-item__error').count()
check('空表单提交被校验拦截', errorCount >= 3, `错误提示=${errorCount} 条`)

// ---------- 4. 填写表单 ----------
await page.fill('input[placeholder="4-50 位字母/数字/下划线"]', newUser.username)
await page.fill('input[placeholder="真实姓名"]', newUser.realName)
const pwdInputs = page.locator('input[type="password"]')
await pwdInputs.nth(0).fill(newUser.password)
await pwdInputs.nth(1).fill(newUser.password)
await page.fill('input[placeholder="请输入学号"]', newUser.studentNo)

// 选择社团
await page.click('.el-select')
await page.waitForTimeout(500)
await page.locator('.el-select-dropdown__item').first().click()

// 勾选协议
await page.locator('.agreement-row .el-checkbox').click()

// 关掉上一步的空表单提示，等动画结束，截一张干净的图
await page.evaluate(() => {
  document.querySelectorAll('.el-message').forEach((el) => el.remove())
})
await page.waitForTimeout(600)
await page.screenshot({ path: 'docs/screenshots/18-register.png' })
console.log('     截图: docs/screenshots/18-register.png')

// ---------- 5. 提交注册 ----------
await page.click('button:has-text("注 册")')
await page.waitForURL('**/dashboard', { timeout: 20000 })
await page.waitForSelector('.sidebar-menu', { timeout: 15000 })
await page.waitForTimeout(1200)
check('注册成功后自动登录进入工作台', page.url().includes('/dashboard'))

const displayName = await page.locator('.navbar .username').innerText()
check('右上角显示新用户姓名', displayName.includes(newUser.realName), displayName)

const menuText = await page.locator('.sidebar-menu').innerText()
check('新用户为学生角色菜单（无审批菜单）', !menuText.includes('经费审批'), menuText.replace(/\n/g, ' '))

await page.screenshot({ path: 'docs/screenshots/19-register-dashboard.png' })
console.log('     截图: docs/screenshots/19-register-dashboard.png')

// ---------- 6. 刷新保持登录态 ----------
await page.reload({ waitUntil: 'networkidle' })
await page.waitForTimeout(800)
check('刷新后登录态保持', page.url().includes('/dashboard'))

// ---------- 7. 退出后用新账号重新登录 ----------
await page.evaluate(() => {
  localStorage.clear()
  sessionStorage.clear()
})
await page.goto(`${BASE}/login`, { waitUntil: 'networkidle' })
await page.fill('input[placeholder="用户名"]', newUser.username)
await page.fill('input[placeholder="密码"]', newUser.password)
await page.click('button:has-text("登 录")')
await page.waitForURL('**/dashboard', { timeout: 20000 })
check('新账号可正常登录', page.url().includes('/dashboard'))

// ---------- 8. 重复用户名注册被拒 ----------
await page.evaluate(() => {
  localStorage.clear()
  sessionStorage.clear()
})
await page.goto(`${BASE}/register`, { waitUntil: 'networkidle' })
await page.fill('input[placeholder="4-50 位字母/数字/下划线"]', newUser.username)
await page.fill('input[placeholder="真实姓名"]', '重复用户')
await page.locator('input[type="password"]').nth(0).fill('abc123456')
await page.locator('input[type="password"]').nth(1).fill('abc123456')
await page.fill('input[placeholder="请输入学号"]', `D${Date.now().toString().slice(-8)}`)
await page.click('.el-select')
await page.waitForTimeout(500)
await page.locator('.el-select-dropdown__item').first().click()
await page.locator('.agreement-row .el-checkbox').click()
await page.click('button:has-text("注 册")')
await page.waitForTimeout(2000)
const stillOnRegister = page.url().includes('/register')
const toastText = await page.locator('.el-message').innerText().catch(() => '')
check('重复用户名注册被拒绝', stillOnRegister, `提示=${toastText.replace(/\n/g, ' ').trim()}`)

await browser.close()

const passed = results.filter((r) => r.ok).length
console.log('')
console.log(`=== 汇总：${passed}/${results.length} 通过 ===`)
if (consoleErrors.length) {
  console.log(`控制台错误 ${consoleErrors.length} 条：`)
  consoleErrors.slice(0, 8).forEach((e) => console.log('  - ' + e))
} else {
  console.log('控制台无错误')
}
if (passed !== results.length) {
  results.filter((r) => !r.ok).forEach((f) => console.log(`  失败项: ${f.name} ${f.extra}`))
  process.exitCode = 1
}
console.log('')
console.log(`已注册测试账号：${newUser.username}（可用 scripts/cleanup-test-user.sh 清理）`)
