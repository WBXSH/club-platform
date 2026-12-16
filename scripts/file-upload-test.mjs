#!/usr/bin/env node
/**
 * 票据上传/预览/下载接口验证（真实 HTTP，无 mock）
 *
 * 覆盖：
 *   1. 学生上传 PNG，返回 url/downloadUrl，文件可读且字节一致
 *   2. 未登录 40100、其他学生 40300、审核员/管理员可读
 *   3. 伪造扩展名、非法类型被拒
 *   4. 上传后的 URL 写入结项单，活动详情/结项详情都能拿到 attachments
 *
 * 前置：后端 127.0.0.1:8080（dev profile），上传目录可写（默认 backend/uploads）。
 * 用法：node scripts/file-upload-test.mjs
 */
const BASE = 'http://127.0.0.1:8080/api'

const results = []
const check = (name, ok, extra = '') => {
  results.push({ name, ok })
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${name}${extra ? ' | ' + extra : ''}`)
}

async function call(method, path, body, token) {
  const headers = { 'Content-Type': 'application/json' }
  if (token) headers.Authorization = `Bearer ${token}`
  const res = await fetch(BASE + path, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body)
  })
  return res.json()
}

async function login(username, password = '123456') {
  const r = await call('POST', '/auth/login', { username, password })
  if (r.code !== 200) throw new Error(`登录失败 ${username}: ${r.message}`)
  return r.data.token
}

/** 1x1 PNG，文件头合法，用于验证「扩展名 + magic」 */
const PNG = Buffer.from(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAFgwJ/lz8cAAAAAElFTkSuQmCC',
  'base64'
)

async function upload(token, bytes, name, type) {
  const form = new FormData()
  form.append('file', new Blob([bytes], { type }), name)
  const headers = token ? { Authorization: `Bearer ${token}` } : {}
  const res = await fetch(`${BASE}/files/upload`, { method: 'POST', headers, body: form })
  return res.json()
}

function future(hours) {
  const d = new Date(Date.now() + hours * 3600 * 1000)
  const p = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`
}

async function main() {
  const student = await login('student01')
  const otherStudent = await login('student02')
  const teacher = await login('teacher01')
  const admin = await login('admin01')

  console.log('=== 1. 上传与读取 ===')
  const up = await upload(student, PNG, '测试票据.png', 'image/png')
  check('学生上传 PNG', up.code === 200 && /^[a-f0-9]{32}$/.test(up.data?.id || ''), up.message)
  const file = up.data
  check('返回站内 URL 与下载地址',
    file.url === `/api/files/${file.id}` && file.downloadUrl === `/api/files/${file.id}/download`,
    `${file.url} / ${file.downloadUrl}`)
  check('原始文件名与类型', file.name === '测试票据.png' && file.contentType === 'image/png',
    `${file.name} ${file.contentType}`)

  const meta = await call('GET', `/files/${file.id}/meta`, undefined, student)
  check('元数据可读', meta.code === 200 && meta.data.name === '测试票据.png', meta.message)

  const preview = await fetch(`${BASE}/files/${file.id}`, {
    headers: { Authorization: `Bearer ${student}` }
  })
  const bytes = Buffer.from(await preview.arrayBuffer())
  check('预览返回 image/png 且字节一致',
    preview.status === 200 && preview.headers.get('content-type').includes('image/png') && bytes.equals(PNG),
    `content-type=${preview.headers.get('content-type')} size=${bytes.length}`)

  const download = await fetch(`${BASE}/files/${file.id}/download`, {
    headers: { Authorization: `Bearer ${student}` }
  })
  const disposition = download.headers.get('content-disposition') || ''
  check('下载返回 attachment 且带原始文件名',
    download.status === 200 && /attachment/i.test(disposition) && disposition.includes('%E6%B5%8B%E8%AF%95%E7%A5%A8%E6%8D%AE.png'),
    disposition)

  console.log('\n=== 2. 鉴权 ===')
  const anonymous = await fetch(`${BASE}/files/${file.id}`)
  const anonymousBody = await anonymous.json()
  check('未登录读取 -> 40100', anonymousBody.code === 40100, anonymousBody.message)

  const cross = await call('GET', `/files/${file.id}/meta`, undefined, otherStudent)
  check('其他学生读取 -> 40300', cross.code === 40300, cross.message)

  for (const [role, token] of [['审核员', teacher], ['管理员', admin]]) {
    const r = await call('GET', `/files/${file.id}/meta`, undefined, token)
    check(`${role}可读取票据`, r.code === 200, r.message)
  }

  console.log('\n=== 3. 非法文件 ===')
  const txt = await upload(student, Buffer.from('hello'), '票据.txt', 'text/plain')
  check('非白名单扩展名被拒', txt.code === 40001 && /仅支持/.test(txt.message), txt.message)
  const fake = await upload(student, Buffer.from('<html><script>alert(1)</script></html>'), '伪造.png', 'image/png')
  check('伪造文件头被拒', fake.code === 40001 && /不匹配/.test(fake.message), fake.message)

  console.log('\n=== 3.1 删除未引用票据 ===')
  const temp = await upload(student, PNG, '待删除.png', 'image/png')
  const deleted = await call('DELETE', `/files/${temp.data.id}`, undefined, student)
  check('未引用票据可删除', deleted.code === 200 && deleted.data === true, deleted.message)
  const deletedMeta = await call('GET', `/files/${temp.data.id}/meta`, undefined, student)
  check('删除后元数据不可读', deletedMeta.code === 40400, deletedMeta.message)

  console.log('\n=== 4. 结项单引用票据 URL ===')
  const activity = await call('POST', '/activities', {
    title: '自动化测试-票据上传',
    category: 'ART',
    location: '测试场地',
    startTime: future(1),
    endTime: future(4),
    expectedParticipants: 10,
    description: '票据上传验证',
    applyAmount: 1000,
    items: [
      { itemName: '物料', itemType: 'MATERIAL', amount: 600, remark: '测试' },
      { itemName: '场地', itemType: 'VENUE', amount: 400, remark: '测试' }
    ]
  }, student)
  check('创建活动', activity.code === 200, activity.message)
  const activityId = activity.data.id

  await call('POST', `/activities/${activityId}/submit`, {}, student)
  await call('POST', `/activities/${activityId}/review`, { action: 'APPROVE', comment: '同意' }, teacher)
  await call('POST', `/activities/${activityId}/fund-approve`, { action: 'APPROVE', approvedAmount: 1000 }, admin)
  await call('POST', `/activities/${activityId}/start`, {}, student)
  const finish = await call('POST', `/activities/${activityId}/finish`, {
    actualAmount: 900,
    invoiceCount: 1,
    summary: '票据上传验证',
    attachmentUrls: file.url
  }, student)
  check('提交结项（带票据 URL）', finish.code === 200, finish.message)

  const detail = await call('GET', `/activities/${activityId}`, undefined, student)
  const attachments = detail.data?.settlement?.attachments || []
  check('活动详情返回票据列表', attachments.length === 1 && attachments[0] === file.url,
    JSON.stringify(attachments))

  const settleId = detail.data?.settlement?.id
  const settle = await call('GET', `/settlements/${settleId}`, undefined, admin)
  check('结项详情返回票据列表', (settle.data?.attachments || []).includes(file.url),
    JSON.stringify(settle.data?.attachments))

  console.log('\n=== 5. 已引用票据不允许删除 ===')
  const deleteReferenced = await call('DELETE', `/files/${file.id}`, undefined, student)
  check('已引用票据返回 false 且不删除', deleteReferenced.code === 200 && deleteReferenced.data === false,
    deleteReferenced.message)
  const referencedMeta = await call('GET', `/files/${file.id}/meta`, undefined, admin)
  check('已引用票据仍可读取', referencedMeta.code === 200, referencedMeta.message)
}

try {
  await main()
} catch (e) {
  check('脚本执行未抛异常', false, e.message)
  console.error(e)
}

const passed = results.filter((r) => r.ok).length
console.log(`\n=== 结果 ${passed}/${results.length} ===`)
process.exit(passed === results.length ? 0 : 1)
