#!/usr/bin/env node
/**
 * 三角色注册链路端到端测试（真实浏览器 + 真实后端）
 *
 * 覆盖需求：
 *   1. 审核员自助注册 → 状态「待审核」→ 无法登录
 *   2. 管理员在「用户管理 → 审核员申请」审批通过 → 审核员可登录且菜单正确
 *   3. 管理员在「用户管理 → 新增管理员」创建管理员 → 新管理员可登录并访问用户管理
 *   4. 学生/匿名无法创建管理员（接口层 40300/40100，已在 api 冒烟中覆盖）
 *
 * 用法：node scripts/ui-role-register-test.mjs [baseUrl]
 * 产物：docs/screenshots/20-register-reviewer.png、21-pending-reviewers.png、
 *       22-admin-create-dialog.png、23-reviewer-dashboard.png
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

const stamp = Date.now().toString().slice(-7)
const reviewer = { username: `trev${stamp}`, password: 'rev123456', realName: '浏览器老师' }
const newAdmin = { username: `tadm${stamp}`, password: 'adm123456', realName: '浏览器管理员' }

const browser = await chromium.launch({ executablePath: EDGE, headless: true })
const context = await browser.newContext({ viewport: { width: 1366, height: 900 } })
const page = await context.newPage()
page.on('console', (m) => m.type() === 'error' && consoleErrors.push(m.text()))
page.on('pageerror', (e) => consoleErrors.push('pageerror: ' + e.message))

async function login(username, password) {
  await page.goto(`${BASE}/login`, { waitUntil: 'networkidle' })
  await page.fill('input[placeholder="用户名"]', username)
  await page.fill('input[placeholder="密码"]', password)
  await page.click('button:has-text("登 录")')
}

async function clearAuth() {
  await page.evaluate(() => {
    localStorage.clear()
    sessionStorage.clear()
  })
}

console.log('=== 三角色注册链路端到端测试 ===')
console.log('时间:', new Date().toISOString().replace('T', ' ').substring(0, 19))
console.log('审核员:', reviewer.username, ' 管理员:', newAdmin.username)
console.log('')

// ---------- 1. 审核员注册 ----------
await page.goto(`${BASE}/register`, { waitUntil: 'networkidle' })
await page.click('.role-switch .el-radio-button:nth-child(2)')
await page.waitForTimeout(400)
check('切换为「审核员注册」', (await page.locator('text=审核员注册').count()) > 0)
check('审核员模式隐藏学号字段', (await page.locator('input[placeholder="请输入学号"]').count()) === 0)
check('审核员模式提示需管理员审核', (await page.locator('text=审核员账号需要管理员审批').count()) > 0)

await page.fill('input[placeholder="4-50 位字母/数字/下划线"]', reviewer.username)
await page.fill('input[placeholder="真实姓名"]', reviewer.realName)
await page.locator('input[type="password"]').nth(0).fill(reviewer.password)
await page.locator('input[type="password"]').nth(1).fill(reviewer.password)
await page.click('.el-select')
await page.waitForTimeout(500)
await page.locator('.el-select-dropdown__item').first().click()
await page.locator('.agreement-row .el-checkbox').click()
await page.evaluate(() => document.querySelectorAll('.el-message').forEach((el) => el.remove()))
await page.waitForTimeout(400)
await page.screenshot({ path: 'docs/screenshots/20-register-reviewer.png' })
console.log('     截图: docs/screenshots/20-register-reviewer.png')

await page.click('button:has-text("提交审核申请")')
await page.waitForTimeout(1800)
const submitted = await page.locator('.el-message-box').innerText().catch(() => '')
check('提交后弹出「待审核」提示', submitted.includes('管理员审批通过'), submitted.replace(/\n/g, ' ').substring(0, 60))

await page.click('.el-message-box__btns button')
await page.waitForURL('**/login**', { timeout: 15000 })
check('提交后回到登录页并预填用户名', (await page.inputValue('input[placeholder="用户名"]')) === reviewer.username)

// ---------- 2. 待审核账号无法登录 ----------
await page.fill('input[placeholder="密码"]', reviewer.password)
await page.click('button:has-text("登 录")')
await page.waitForTimeout(1500)
const loginErr = await page.locator('.el-message').innerText().catch(() => '')
check('待审核账号登录被拒', loginErr.includes('待管理员审核'), loginErr.replace(/\n/g, ' ').substring(0, 50))
check('仍停留在登录页', page.url().includes('/login'))

// ---------- 3. 管理员审批 ----------
await clearAuth()
await login('admin01', '123456')
await page.waitForURL('**/dashboard', { timeout: 20000 })
await page.goto(`${BASE}/users`, { waitUntil: 'networkidle' })
await page.waitForTimeout(800)

const badge = await page.locator('.tab-count').innerText().catch(() => '')
check('审核员申请页签显示待办角标', Number(badge) >= 1, `角标=${badge}`)

await page.click('text=审核员申请')
await page.waitForTimeout(1200)
await page.screenshot({ path: 'docs/screenshots/21-pending-reviewers.png' })
console.log('     截图: docs/screenshots/21-pending-reviewers.png')

const row = page.locator('.el-table__body tr', { hasText: reviewer.username })
check('待审核列表中出现该申请', (await row.count()) > 0)

await row.locator('button:has-text("通过")').click()
await page.waitForTimeout(600)
await page.click('.el-message-box__btns button.el-button--primary')
await page.waitForTimeout(1800)
const approveMsg = await page.locator('.el-message').innerText().catch(() => '')
check('审批通过成功', approveMsg.includes('已通过'), approveMsg.replace(/\n/g, ' ').substring(0, 40))
check('审批后该行从待审核列表移除', (await page.locator('.el-table__body tr', { hasText: reviewer.username }).count()) === 0)

// ---------- 4. 管理员创建管理员 ----------
await page.click('text=用户列表')
await page.waitForTimeout(500)
await page.click('button:has-text("新增管理员")')
await page.waitForTimeout(600)
await page.fill('.el-dialog input[placeholder="4-50 位字母/数字/下划线"]', newAdmin.username)
await page.fill('.el-dialog input[placeholder="真实姓名"]', newAdmin.realName)
await page.fill('.el-dialog input[type="password"]', newAdmin.password)
await page.screenshot({ path: 'docs/screenshots/22-admin-create-dialog.png' })
console.log('     截图: docs/screenshots/22-admin-create-dialog.png')
await page.click('.el-dialog__footer button.el-button--primary')
await page.waitForTimeout(1800)
const createMsg = await page.locator('.el-message').innerText().catch(() => '')
check('创建管理员成功', createMsg.includes('创建成功'), createMsg.replace(/\n/g, ' ').substring(0, 40))

// ---------- 5. 审核员登录并核对菜单 ----------
await clearAuth()
await login(reviewer.username, reviewer.password)
await page.waitForURL('**/dashboard', { timeout: 20000 })
await page.waitForTimeout(1000)
check('审批通过后审核员可登录', page.url().includes('/dashboard'))
const menu = await page.locator('.sidebar-menu').innerText()
check('审核员菜单含「待我审核」', menu.includes('待我审核'), menu.replace(/\n/g, ' '))
check('审核员菜单不含「经费审批」', !menu.includes('经费审批'))
await page.screenshot({ path: 'docs/screenshots/23-reviewer-dashboard.png' })
console.log('     截图: docs/screenshots/23-reviewer-dashboard.png')

// ---------- 6. 新管理员登录并访问用户管理 ----------
await clearAuth()
await login(newAdmin.username, newAdmin.password)
await page.waitForURL('**/dashboard', { timeout: 20000 })
await page.goto(`${BASE}/users`, { waitUntil: 'networkidle' })
await page.waitForTimeout(800)
check('新管理员可打开用户管理', page.url().includes('/users') && (await page.locator('.el-table__body tr').count()) > 0)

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
console.log(`测试账号：审核员 ${reviewer.username}、管理员 ${newAdmin.username}（可用 scripts/cleanup-test-user.sh 清理）`)
