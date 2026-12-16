#!/usr/bin/env node
/**
 * G01 前端端到端冒烟测试（真实浏览器 + 真实后端，无 mock）
 * 使用本机已安装的 Edge 驱动，不下载浏览器。
 *
 * 用法：node scripts/ui-smoke-test.mjs [baseUrl]
 * 默认 http://127.0.0.1:4173（npm run preview 的生产构建产物）
 *
 * 产物：docs/screenshots/*.png（页面截图）、控制台错误清单
 */
import { createRequire } from 'node:module'
import { mkdirSync } from 'node:fs'
import { join, dirname } from 'node:path'
import { fileURLToPath } from 'node:url'

// playwright-core 安装在 frontend/node_modules，这里按该目录解析，避免在根目录再装一份
const requireFromFrontend = createRequire(new URL('../frontend/package.json', import.meta.url))
const { chromium } = requireFromFrontend('playwright-core')

const BASE = process.argv[2] || 'http://127.0.0.1:4173'
const EDGE = 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe'

const root = join(dirname(fileURLToPath(import.meta.url)), '..')
const shotDir = join(root, 'docs', 'screenshots')
mkdirSync(shotDir, { recursive: true })

const results = []
const consoleErrors = []

function check(name, ok, extra) {
  results.push({ name, ok, extra: extra || '' })
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${name}${extra ? ' | ' + extra : ''}`)
}

async function shot(page, name) {
  const file = join(shotDir, `${name}.png`)
  await page.screenshot({ path: file, fullPage: true })
  console.log(`     截图: docs/screenshots/${name}.png`)
}

async function login(page, username, password) {
  await page.goto(`${BASE}/login`, { waitUntil: 'networkidle' })
  await page.fill('input[placeholder="用户名"]', username)
  await page.fill('input[placeholder="密码"]', password)
  await page.click('button:has-text("登 录")')
  await page.waitForURL('**/dashboard', { timeout: 20000 })
  await page.waitForLoadState('networkidle')
}

async function logout(page) {
  // 403/404 等公共页没有顶栏，直接清本地存储再回登录页更稳妥
  await page.evaluate(() => {
    localStorage.clear()
    sessionStorage.clear()
  })
  await page.goto(`${BASE}/login`, { waitUntil: 'networkidle' })
}

async function gotoPage(page, path, readySelector) {
  await page.goto(`${BASE}${path}`, { waitUntil: 'networkidle' })
  if (readySelector) await page.waitForSelector(readySelector, { timeout: 15000 })
  // 等待路由切换动画（fade 0.18s）结束，避免截到上一页
  await page.waitForTimeout(400)
}

async function main() {
  console.log('=== G01 前端端到端冒烟测试 ===')
  console.log('时间:', new Date().toISOString().replace('T', ' ').substring(0, 19))
  console.log('baseUrl:', BASE)
  console.log('')

  const browser = await chromium.launch({ executablePath: EDGE, headless: true })
  const context = await browser.newContext({ viewport: { width: 1366, height: 768 } })
  const page = await context.newPage()

  page.on('console', (msg) => {
    if (msg.type() === 'error') consoleErrors.push(msg.text())
  })
  page.on('pageerror', (err) => consoleErrors.push('pageerror: ' + err.message))

  // ---------- 1. 登录拦截 ----------
  await page.goto(`${BASE}/activities`, { waitUntil: 'networkidle' })
  check('未登录访问受保护页面被重定向到登录页', page.url().includes('/login'), page.url())
  check('登录页携带 redirect 参数', page.url().includes('redirect'), page.url())
  await shot(page, '01-login')

  // ---------- 2. 学生登录 ----------
  await login(page, 'student01', '123456')
  check('学生登录成功进入工作台', page.url().includes('/dashboard'))
  const sidebarText = await page.locator('.sidebar-menu').innerText()
  check('学生菜单包含 我的活动', sidebarText.includes('活动管理'), sidebarText.replace(/\n/g, ' '))
  check('学生菜单不含 经费审批', !sidebarText.includes('经费审批'))
  await shot(page, '02-dashboard-student')

  // ---------- 3. 活动列表 ----------
  await page.click('.sidebar-menu >> text=活动管理')
  await page.waitForURL('**/activities', { timeout: 15000 })
  await page.waitForSelector('text=支持关键字、状态、社团、类别、时间区间多条件筛选', { timeout: 15000 })
  await page.waitForTimeout(500)
  const rowCount = await page.locator('.page-card .el-table__body tr').count()
  check('学生活动列表有数据', rowCount > 0, `行数=${rowCount}`)
  await shot(page, '03-activity-list-student')

  // ---------- 4. 活动详情 ----------
  await page.locator('.el-table__body tr').first().locator('a, .el-link').first().click()
  await page.waitForURL(/\/activities\/\d+$/, { timeout: 15000 })
  await page.waitForLoadState('networkidle')
  const detailText = await page.locator('.el-descriptions').first().innerText()
  check('详情页展示基本信息', detailText.includes('活动名称'))
  check('详情页展示审批时间线', (await page.locator('text=审批时间线').count()) > 0)
  await shot(page, '04-activity-detail')

  // ---------- 5. 发起申请表单 ----------
  await gotoPage(page, '/activities/create', 'text=经费明细')
  const formVisible = await page.locator('text=经费明细').count()
  check('新增申请表单渲染', formVisible > 0)
  await shot(page, '05-activity-form')

  // ---------- 6. 统计页 ----------
  await page.setViewportSize({ width: 1366, height: 1280 })
  await gotoPage(page, '/statistics', 'text=经费使用率（核心）')
  await page.waitForTimeout(800)
  const usageText = await page.locator('.stat-card').first().innerText()
  check('统计页展示经费使用率', usageText.includes('经费使用率'), usageText.replace(/\n/g, ' '))
  const cards = await page.locator('.stat-card').count()
  check('统计页指标卡数量', cards === 4, `实际=${cards}`)
  await shot(page, '06-statistics-student')
  await page.setViewportSize({ width: 1366, height: 768 })

  // ---------- 7. 个人中心 ----------
  await gotoPage(page, '/profile', 'text=资料编辑')
  check('个人中心展示资料表单', (await page.locator('text=资料编辑').count()) > 0)
  await shot(page, '07-profile')

  // ---------- 8. 学生越权访问管理员页面 ----------
  await page.goto(`${BASE}/users`, { waitUntil: 'networkidle' })
  await page.waitForSelector('text=无权访问', { timeout: 15000 }).catch(() => {})
  check('学生访问用户管理被守卫拦到 403', page.url().includes('/403'), page.url())
  await shot(page, '08-403')

  await logout(page)

  // ---------- 9. 管理员登录 ----------
  await login(page, 'admin01', '123456')
  const adminMenu = await page.locator('.sidebar-menu').innerText()
  check('管理员菜单包含 经费审批', adminMenu.includes('经费审批'))
  check('管理员菜单包含 结项审批', adminMenu.includes('结项审批'))
  check('管理员菜单包含 用户管理', adminMenu.includes('用户管理'))
  await shot(page, '09-dashboard-admin')

  await gotoPage(page, '/approvals/fund', 'text=待经费审批')
  const fundRows = await page.locator('.el-table__body tr').count()
  check('经费审批列表有数据', fundRows > 0, `行数=${fundRows}`)
  await shot(page, '10-approval-fund')

  await gotoPage(page, '/approvals/review', 'text=待我审核')
  await shot(page, '11-approval-review')

  await gotoPage(page, '/approvals/settlement', 'text=结项审批')
  await shot(page, '12-approval-settlement')

  await page.setViewportSize({ width: 1366, height: 1280 })
  await gotoPage(page, '/statistics', 'text=经费使用率（核心）')
  await page.waitForTimeout(800)
  const adminUsage = await page.locator('.stat-card').first().innerText()
  check('管理员统计页经费使用率非零', !/0\.00%/.test(adminUsage), adminUsage.replace(/\n/g, ' '))
  await shot(page, '13-statistics-admin')
  await page.setViewportSize({ width: 1366, height: 768 })

  await gotoPage(page, '/clubs', 'text=社团管理')
  check('社团管理页可访问', (await page.locator('.el-table__body tr').count()) > 0)
  await shot(page, '14-clubs')

  await gotoPage(page, '/users', 'text=用户管理')
  check('用户管理页可访问', (await page.locator('.el-table__body tr').count()) > 0)
  await shot(page, '15-users')

  await logout(page)

  // ---------- 10. 审核员登录 ----------
  await login(page, 'teacher01', '123456')
  const teacherMenu = await page.locator('.sidebar-menu').innerText()
  check('审核员菜单包含 待我审核', teacherMenu.includes('待我审核'))
  check('审核员菜单不含 经费审批', !teacherMenu.includes('经费审批'))
  await gotoPage(page, '/approvals/review', 'text=待我审核')
  await shot(page, '16-approval-review-teacher')
  await logout(page)

  // ---------- 11. 404 ----------
  await page.goto(`${BASE}/not-exist-page`, { waitUntil: 'networkidle' })
  check('未匹配路由落到 404', (await page.locator('text=404').count()) > 0)

  // ---------- 12. 补拍：有待办数据的学生工作台（student02 有 2 条被驳回单据）----------
  await login(page, 'student02', '123456')
  await page.waitForSelector('.el-table__body tr', { timeout: 20000 })
  await page.waitForTimeout(600)
  const todoRows = await page.locator('.page-card .el-table__body tr').count()
  check('student02 工作台有待办数据', todoRows > 0, `行数=${todoRows}`)
  await shot(page, '17-dashboard-student02-todo')
  await logout(page)

  await browser.close()

  const passed = results.filter((r) => r.ok).length
  console.log('')
  console.log(`=== 汇总：${passed}/${results.length} 通过 ===`)
  if (consoleErrors.length) {
    console.log(`控制台错误 ${consoleErrors.length} 条：`)
    consoleErrors.slice(0, 10).forEach((e) => console.log('  - ' + e))
  } else {
    console.log('控制台无错误')
  }
  const failed = results.filter((r) => !r.ok)
  if (failed.length) {
    failed.forEach((f) => console.log(`  失败项: ${f.name} ${f.extra}`))
    process.exitCode = 1
  }
}

main().catch((e) => {
  console.error('测试异常终止:', e)
  process.exitCode = 2
})
