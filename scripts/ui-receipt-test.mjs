#!/usr/bin/env node
/**
 * 结项票据上传 → 审核页预览/下载 端到端验证（真实浏览器 + 真实后端）
 *
 * 流程：
 *   1. 接口准备一条 student01 的 IN_PROGRESS 活动
 *   2. 学生进入详情 → 结束并提交结项 → 选择本地票据图片 → 看到缩略图 → 提交
 *   3. 管理员进入结项审批 → 查看结项单 → 抽屉里看到缩略图 → 点击预览 → 下载
 *
 * 前置：后端 8080、前端 preview 4173（npm run preview），Edge 已安装。
 * 产物：docs/screenshots/25-receipt-upload.png、26-receipt-approval.png、27-receipt-preview.png
 */
import { createRequire } from 'node:module'
import { mkdirSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import path from 'node:path'

const requireFromFrontend = createRequire(new URL('../frontend/package.json', import.meta.url))
const { chromium } = requireFromFrontend('playwright-core')

const BASE = process.argv[2] || 'http://127.0.0.1:4173'
const API = 'http://127.0.0.1:8080/api'
const EDGE = 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe'
const here = path.dirname(fileURLToPath(import.meta.url))
const RECEIPT = path.join(here, 'fixtures', 'receipt.png')
const TITLE = `自动化测试-票据预览-${Date.now().toString().slice(-6)}`

mkdirSync('docs/screenshots', { recursive: true })

const results = []
const consoleErrors = []
const check = (name, ok, extra = '') => {
  results.push({ name, ok })
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${name}${extra ? ' | ' + extra : ''}`)
}

async function api(pathname, body, token) {
  const headers = { 'Content-Type': 'application/json' }
  if (token) headers.Authorization = `Bearer ${token}`
  const res = await fetch(API + pathname, {
    method: 'POST',
    headers,
    body: body === undefined ? undefined : JSON.stringify(body)
  })
  return res.json()
}

async function login(username) {
  const r = await api('/auth/login', { username, password: '123456' })
  if (r.code !== 200) throw new Error(`登录失败 ${username}: ${r.message}`)
  return r.data.token
}

function future(hours) {
  const d = new Date(Date.now() + hours * 3600 * 1000)
  const p = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`
}

async function prepareActivity() {
  const student = await login('student01')
  const teacher = await login('teacher01')
  const admin = await login('admin01')
  const created = await api('/activities', {
    title: TITLE,
    category: 'SPORTS',
    location: '体育馆',
    startTime: future(1),
    endTime: future(4),
    expectedParticipants: 20,
    description: '票据上传与审核预览验证',
    applyAmount: 1000,
    items: [
      { itemName: '场地', itemType: 'VENUE', amount: 600, remark: '测试' },
      { itemName: '物料', itemType: 'MATERIAL', amount: 400, remark: '测试' }
    ]
  }, student)
  if (created.code !== 200) throw new Error('创建活动失败: ' + created.message)
  const id = created.data.id
  for (const [pathname, body, token] of [
    [`/activities/${id}/submit`, {}, student],
    [`/activities/${id}/review`, { action: 'APPROVE', comment: '同意' }, teacher],
    [`/activities/${id}/fund-approve`, { action: 'APPROVE', approvedAmount: 1000 }, admin],
    [`/activities/${id}/start`, {}, student]
  ]) {
    const r = await api(pathname, body, token)
    if (r.code !== 200) throw new Error(`${pathname} 失败: ${r.message}`)
  }
  return id
}

async function uiLogin(page, username) {
  await page.goto(`${BASE}/login`, { waitUntil: 'networkidle' })
  await page.fill('input[placeholder="用户名"]', username)
  await page.fill('input[placeholder="密码"]', '123456')
  await page.click('button:has-text("登 录")')
  await page.waitForURL('**/dashboard', { timeout: 20000 })
}

const activityId = await prepareActivity()
console.log('测试活动 id =', activityId)

const browser = await chromium.launch({ executablePath: EDGE, headless: true })
const page = await (await browser.newContext({ viewport: { width: 1440, height: 960 } })).newPage()
page.on('console', (m) => m.type() === 'error' && consoleErrors.push(m.text()))
page.on('pageerror', (e) => consoleErrors.push('pageerror: ' + e.message))

try {
  console.log('\n=== 1. 学生上传票据并提交结项 ===')
  await uiLogin(page, 'student01')
  await page.goto(`${BASE}/activities/${activityId}`, { waitUntil: 'networkidle' })
  await page.waitForSelector(`text=${TITLE}`, { timeout: 15000 })
  check('进入活动详情', true)

  await page.click('button:has-text("结束并提交结项")')
  await page.waitForSelector('.el-dialog:has-text("结束活动并提交结项")', { timeout: 10000 })

  const fileInput = page.locator('.el-dialog input[type="file"]')
  await fileInput.setInputFiles(RECEIPT)
  await page.waitForSelector('.el-dialog .attachment-card img', { timeout: 30000 })
  check('上传后显示票据缩略图', (await page.locator('.el-dialog .attachment-card img').count()) >= 1)
  check('显示原始文件名', (await page.locator('.el-dialog .attachment-card').innerText()).includes('receipt.png'))

  // 移除后立即清理 MinIO 对象，再重新上传同一张票据
  const deleteResponse = page.waitForResponse(
    (resp) => resp.request().method() === 'DELETE' && resp.url().includes('/api/files/'),
    { timeout: 10000 }
  )
  await page.locator('.el-dialog .attachment-card button:has-text("移除")').first().click()
  const deleteJson = await (await deleteResponse).json()
  await page.waitForSelector('.el-dialog .attachment-card img', { state: 'detached', timeout: 10000 })
  check('移除后缩略图消失', (await page.locator('.el-dialog .attachment-card img').count()) === 0)
  check('移除时真正删除 MinIO 对象', deleteJson.code === 200 && deleteJson.data === true, deleteJson.message)

  await fileInput.setInputFiles(RECEIPT)
  await page.waitForSelector('.el-dialog .attachment-card img', { timeout: 30000 })
  check('重新上传成功', (await page.locator('.el-dialog .attachment-card img').count()) >= 1)

  const amountInput = page.locator('.el-dialog .el-input-number input').first()
  await amountInput.fill('900')
  await amountInput.press('Tab')
  await page.fill('.el-dialog textarea', '票据已上传，申请结项')
  await page.click('.el-dialog button:has-text("提交结项")')
  await page.waitForSelector('.el-dialog:has-text("结束活动并提交结项")', { state: 'hidden', timeout: 20000 })
  await page.waitForSelector('text=结项单', { timeout: 20000 })
  await page.waitForSelector('.page-card .attachment-card img', { timeout: 20000 })
  check('结项单展示票据缩略图', (await page.locator('.page-card .attachment-card img').count()) >= 1)
  await page.locator('.page-card .attachment-card').first().scrollIntoViewIfNeeded()
  await page.waitForTimeout(600)
  await page.screenshot({ path: 'docs/screenshots/25-receipt-upload.png' })
  console.log('     截图: docs/screenshots/25-receipt-upload.png')

  console.log('\n=== 2. 管理员审核页预览与下载 ===')
  await page.evaluate(() => {
    localStorage.clear()
    sessionStorage.clear()
  })
  await uiLogin(page, 'admin01')
  await page.goto(`${BASE}/approvals/settlement`, { waitUntil: 'networkidle' })
  const row = page.locator('tr', { hasText: TITLE }).first()
  await row.waitFor({ timeout: 15000 })
  await row.locator('button:has-text("查看")').click()
  await page.waitForSelector('.el-drawer .attachment-card img', { timeout: 20000 })
  await page.waitForTimeout(700)
  check('审核抽屉直接显示票据缩略图', (await page.locator('.el-drawer .attachment-card img').count()) >= 1)
  await page.screenshot({ path: 'docs/screenshots/26-receipt-approval.png' })
  console.log('     截图: docs/screenshots/26-receipt-approval.png')

  await page.locator('.el-drawer .attachment-card .thumb').first().click()
  await page.waitForSelector('.el-dialog .preview-image', { state: 'visible', timeout: 15000 })
  await page.waitForTimeout(700)
  check('点击缩略图打开图片预览', await page.locator('.el-dialog .preview-image').isVisible())
  await page.screenshot({ path: 'docs/screenshots/27-receipt-preview.png' })
  console.log('     截图: docs/screenshots/27-receipt-preview.png')

  const downloadPromise = page.waitForEvent('download', { timeout: 15000 }).catch(() => null)
  await page.click('.el-dialog button:has-text("下载")')
  const download = await downloadPromise
  check('预览弹窗可下载票据', !!download, download ? `filename=${download.suggestedFilename()}` : '未触发下载')
  if (download) {
    check('下载文件名为原始文件名', download.suggestedFilename().includes('receipt.png'),
      download.suggestedFilename())
  }
} catch (e) {
  check('脚本执行未抛异常', false, e.message)
  console.error(e)
} finally {
  await browser.close()
}

const passed = results.filter((r) => r.ok).length
console.log(`\n=== 汇总 ${passed}/${results.length} ===`)
if (consoleErrors.length) {
  console.log('控制台错误：')
  consoleErrors.slice(0, 5).forEach((e) => console.log('  - ' + e))
}
process.exit(passed === results.length ? 0 : 1)
