#!/usr/bin/env node
/**
 * G01 后端接口冒烟测试（真实 HTTP 调用，不含任何 mock）
 * 覆盖：登录鉴权 / 数据范围越权 / 主流程 7 步 / 异常分支（经费超额、取消）/
 *       并发重复提交 / 统计接口
 *
 * 用法：
 *   node scripts/api-smoke-test.mjs [baseUrl]
 * 默认 baseUrl = http://127.0.0.1:8080/api
 */

const BASE = (process.argv[2] || 'http://127.0.0.1:8080/api').replace(/\/$/, '');

const results = [];
let token = {};

function now() {
  return new Date().toISOString().replace('T', ' ').substring(0, 19);
}

async function call(method, path, body, withToken, role) {
  const headers = { 'Content-Type': 'application/json' };
  const tk = withToken === false ? null : (role ? token[role] : token.student);
  if (tk) headers['Authorization'] = 'Bearer ' + tk;
  const res = await fetch(BASE + path, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body)
  });
  let json = null;
  const text = await res.text();
  try {
    json = JSON.parse(text);
  } catch {
    json = { raw: text };
  }
  return { http: res.status, body: json };
}

function check(name, actual, expected, extra) {
  const pass = String(actual) === String(expected);
  results.push({ name, expected, actual: String(actual), pass, extra: extra || '' });
  console.log(`${pass ? 'PASS' : 'FAIL'} | ${name} | 期望=${expected} 实际=${actual}${extra ? ' | ' + extra : ''}`);
  return pass;
}

function ts(offsetHours) {
  const d = new Date(Date.now() + offsetHours * 3600 * 1000);
  const p = n => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`;
}

function items(total) {
  return [
    { itemName: '测试物料', itemType: 'MATERIAL', amount: (total * 0.6).toFixed(2), remark: '自动化测试明细' },
    { itemName: '测试场地', itemType: 'VENUE', amount: (total * 0.4).toFixed(2), remark: '自动化测试明细' }
  ];
}

async function main() {
  console.log('=== G01 接口冒烟测试 ===');
  console.log('时间:', now());
  console.log('baseUrl:', BASE);
  console.log('');

  // ---------- 1. 认证 ----------
  const health = await call('GET', '/health', undefined, false);
  check('健康检查', health.body.code, 200, 'db=' + (health.body.data && health.body.data.db));

  const badLogin = await call('POST', '/auth/login', { username: 'student01', password: 'wrongpassword' }, false);
  check('错误密码登录被拒', badLogin.body.code, 40100);

  for (const [role, user] of [['student', 'student01'], ['teacher', 'teacher01'], ['admin', 'admin01']]) {
    const r = await call('POST', '/auth/login', { username: user, password: '123456' }, false);
    const ok = check(`登录 ${user}`, r.body.code, 200);
    if (ok) token[role] = r.body.data.token;
  }

  const noToken = await call('GET', '/auth/me', undefined, false);
  check('未带 Token 访问被拦', noToken.body.code, 40100);

  const me = await call('GET', '/auth/me', undefined, true, 'student');
  check('获取当前用户', me.body.data.role, 'STUDENT', 'club=' + me.body.data.clubName);

  // ---------- 2. 数据范围与越权 ----------
  const myList = await call('GET', '/activities?pageNum=1&pageSize=5', undefined, true, 'student');
  check('学生活动列表', myList.body.code, 200, 'total=' + myList.body.data.total);

  const otherDetail = await call('GET', '/activities/2', undefined, true, 'student');
  check('学生访问他人单据 -> 40300', otherDetail.body.code, 40300);

  const teacherScope = await call('GET', '/activities?pageNum=1&pageSize=50', undefined, true, 'teacher');
  check('审核员列表（本社团+所指导）', teacherScope.body.code, 200, 'total=' + teacherScope.body.data.total);

  const crossClub = await call('GET', '/activities/2', undefined, true, 'teacher');
  check('审核员越社团访问 -> 40300', crossClub.body.code, 40300);

  const studentReview = await call('POST', '/activities/7/review', { action: 'APPROVE' }, true, 'student');
  check('学生调用审核接口 -> 40300', studentReview.body.code, 40300);

  // ---------- 3. 主流程 7 步 ----------
  const created = await call('POST', '/activities', {
    title: '自动化测试-主流程活动',
    category: 'ART',
    location: '测试场地A',
    startTime: ts(1),
    endTime: ts(4),
    expectedParticipants: 30,
    description: '接口冒烟测试创建',
    applyAmount: 1200.0,
    items: items(1200)
  }, true, 'student');
  check('创建草稿', created.body.code, 200, 'no=' + (created.body.data && created.body.data.activityNo));
  const actId = created.body.data && created.body.data.id;

  const sumMismatch = await call('POST', '/activities', {
    title: '金额不一致用例', category: 'ART', location: 'X',
    startTime: ts(1), endTime: ts(2), expectedParticipants: 10,
    applyAmount: 1000, items: [{ itemName: 'a', itemType: 'MATERIAL', amount: 500 }]
  }, true, 'student');
  check('明细合计≠申请金额 -> 40001', sumMismatch.body.code, 40001);

  const submitted = await call('POST', `/activities/${actId}/submit`, {}, true, 'student');
  check('提交申请 DRAFT->PENDING_REVIEW', submitted.body.code, 200);

  const dupSubmit = await call('POST', `/activities/${actId}/submit`, {}, true, 'student');
  check('重复提交 -> 40900', dupSubmit.body.code, 40900);

  const review = await call('POST', `/activities/${actId}/review`, { action: 'APPROVE', comment: '同意' }, true, 'teacher');
  check('审核通过 -> PENDING_FUND', review.body.code, 200);

  const selfApprove = await call('POST', `/activities/${actId}/fund-approve`,
    { action: 'APPROVE', approvedAmount: 1000 }, true, 'admin');
  check('经费批准 -> APPROVED', selfApprove.body.code, 200);

  const start = await call('POST', `/activities/${actId}/start`, {}, true, 'student');
  check('开始活动 -> IN_PROGRESS', start.body.code, 200);

  const finish = await call('POST', `/activities/${actId}/finish`, {
    actualAmount: 900, invoiceCount: 3, summary: '测试结项', attachmentUrls: '/upload/test1.jpg'
  }, true, 'student');
  check('结束并提交结项 -> PENDING_SETTLEMENT', finish.body.code, 200);

  const settleList = await call('GET', `/settlements?status=PENDING&pageSize=50&onlyMine=true`, undefined, true, 'student');
  const mine = (settleList.body.data.records || []).filter(r => r.activityId === actId);
  check('结项单已生成', mine.length, 1, mine[0] ? 'id=' + mine[0].id + ' actual=' + mine[0].actualAmount : '');
  const settleId = mine[0] && mine[0].id;

  const audit = await call('POST', `/settlements/${settleId}/audit`, { action: 'PASS', comment: '票据齐全' }, true, 'admin');
  check('结项审批通过 -> SETTLED', audit.body.code, 200);

  const after = await call('GET', `/activities/${actId}`, undefined, true, 'admin');
  check('活动最终状态', after.body.data.activity.status, 'SETTLED');

  const logs = await call('GET', `/activities/${actId}/logs`, undefined, true, 'admin');
  check('状态日志留痕条数', (logs.body.data || []).length, 7,
    (logs.body.data || []).map(l => l.toStatus).join('->'));

  const records = await call('GET', `/activities/${actId}/records`, undefined, true, 'admin');
  check('审批记录条数', (records.body.data || []).length, 3,
    (records.body.data || []).map(r => r.step).join(','));

  // ---------- 4. 异常分支①：经费超额驳回 ----------
  const over = await call('POST', '/activities', {
    title: '自动化测试-超额驳回', category: 'SPORTS', location: '测试场地B',
    startTime: ts(48), endTime: ts(52), expectedParticipants: 50,
    description: '申请 5200 超过单次上限', applyAmount: 5200, items: items(5200)
  }, true, 'student');
  const overId = over.body.data && over.body.data.id;
  await call('POST', `/activities/${overId}/submit`, {}, true, 'student');
  await call('POST', `/activities/${overId}/review`, { action: 'APPROVE', comment: '同意' }, true, 'teacher');

  const hardLimit = await call('POST', `/activities/${overId}/fund-approve`,
    { action: 'APPROVE', approvedAmount: 5200 }, true, 'admin');
  check('批准额超单次上限 -> 42200', hardLimit.body.code, 42200);

  const reject = await call('POST', `/activities/${overId}/fund-approve`,
    { action: 'REJECT', comment: '超额：超出单次活动上限 5000 元' }, true, 'admin');
  check('经费超额驳回 -> 200', reject.body.code, 200);

  const overDetail = await call('GET', `/activities/${overId}`, undefined, true, 'admin');
  check('驳回后状态', overDetail.body.data.activity.status, 'FUND_REJECTED');

  const noComment = await call('POST', `/activities/6/fund-approve`, { action: 'REJECT', comment: '' }, true, 'admin');
  check('经费驳回不填原因 -> 40001', noComment.body.code, 40001);

  // ---------- 5. 异常分支②：活动取消 ----------
  const cancelDraft = await call('POST', '/activities', {
    title: '自动化测试-学生取消', category: 'PUBLIC', location: '测试场地C',
    startTime: ts(72), endTime: ts(76), expectedParticipants: 20,
    description: '草稿取消', applyAmount: 800, items: items(800)
  }, true, 'student');
  const cancelId = cancelDraft.body.data && cancelDraft.body.data.id;
  const cancel = await call('POST', `/activities/${cancelId}/cancel`, { reason: '测试取消' }, true, 'student');
  check('学生取消草稿 -> CANCELLED', cancel.body.code, 200);

  // 管理员取消用例：自建一条已批准活动，不再消费种子单据（否则重复运行会把种子数据改坏）
  const cancelTargetRes = await call('POST', '/activities', {
    title: '自动化测试-管理员取消', category: 'PUBLIC', location: '测试场地D',
    startTime: ts(96), endTime: ts(100), expectedParticipants: 15,
    description: '管理员取消用例', applyAmount: 1000, items: items(1000)
  }, true, 'student');
  const cancelTargetId = cancelTargetRes.body.data && cancelTargetRes.body.data.id;
  await call('POST', `/activities/${cancelTargetId}/submit`, {}, true, 'student');
  await call('POST', `/activities/${cancelTargetId}/review`, { action: 'APPROVE', comment: '同意' }, true, 'teacher');
  await call('POST', `/activities/${cancelTargetId}/fund-approve`,
    { action: 'APPROVE', approvedAmount: 1000 }, true, 'admin');

  const clubBefore = await call('GET', '/clubs/1', undefined, true, 'admin');
  const beforeUsed = Math.round(Number(clubBefore.body.data.budgetUsed));

  const adminCancelNoReason = await call('POST', `/activities/${cancelTargetId}/cancel`, {}, true, 'admin');
  check('管理员取消不填原因 -> 40001', adminCancelNoReason.body.code, 40001);

  const adminCancel = await call('POST', `/activities/${cancelTargetId}/cancel`,
    { reason: '经费调整，暂停活动' }, true, 'admin');
  check('管理员取消已批准活动', adminCancel.body.code, 200);

  const clubAfter = await call('GET', '/clubs/1', undefined, true, 'admin');
  const afterUsed = Math.round(Number(clubAfter.body.data.budgetUsed));
  check('取消后释放占用预算（退回 1000）', beforeUsed - afterUsed, 1000,
    `取消前=${beforeUsed} 取消后=${afterUsed}`);

  // ---------- 6. 统计接口 ----------
  const overview = await call('GET', '/statistics/overview?range=year', undefined, true, 'admin');
  check('统计总览', overview.body.code, 200,
    '使用率=' + overview.body.data.fundUsageRate + '% 活动数=' + overview.body.data.activityTotal
    + ' 通过率=' + overview.body.data.approveRate + '% 平均时长=' + overview.body.data.avgApprovalHours + 'h');

  const fund = await call('GET', '/statistics/fund-by-club', undefined, true, 'admin');
  check('社团经费排名', fund.body.code, 200, '社团数=' + (fund.body.data || []).length
    + ' 首位=' + (fund.body.data[0] && fund.body.data[0].clubName));

  const trend = await call('GET', '/statistics/trend', undefined, true, 'admin');
  check('月度趋势', (trend.body.data || []).length, 6,
    (trend.body.data || []).map(t => t.month + ':' + t.activityCount).join(' '));

  const dist = await call('GET', '/statistics/status-distribution', undefined, true, 'admin');
  check('状态分布 10 项', (dist.body.data || []).length, 10);

  const studentStats = await call('GET', '/statistics/overview?range=year', undefined, true, 'student');
  check('学生统计只看本人', studentStats.body.code, 200, '活动数=' + studentStats.body.data.activityTotal);

  // ---------- 7. 字典与主数据 ----------
  const dict = await call('GET', '/dict/ACTIVITY_CATEGORY', undefined, true, 'student');
  check('活动类别字典', (dict.body.data || []).length, 5);

  const clubs = await call('GET', '/clubs?pageSize=10', undefined, true, 'student');
  // 允许在演示库上直接跑：社团数 >= 6 即可
  check('社团分页', clubs.body.data.total >= 6, true, 'total=' + clubs.body.data.total);

  const userAdmin = await call('GET', '/users?pageSize=20', undefined, true, 'admin');
  // 种子 12 个账号，允许存在自注册/测试账号
  check('用户分页（管理员）', userAdmin.body.data.total >= 12, true, 'total=' + userAdmin.body.data.total);

  const userForbidden = await call('GET', '/users?pageSize=20', undefined, true, 'student');
  check('学生访问用户管理 -> 40300', userForbidden.body.code, 40300);

  // ---------- 汇总 ----------
  const passed = results.filter(r => r.pass).length;
  const failed = results.filter(r => !r.pass);
  console.log('');
  console.log(`=== 汇总：${passed}/${results.length} 通过，${failed.length} 失败 ===`);
  if (failed.length) {
    for (const f of failed) console.log(`  失败项: ${f.name} 期望=${f.expected} 实际=${f.actual}`);
  }
  process.exitCode = failed.length === 0 ? 0 : 1;
}

main().catch(e => {
  console.error('测试异常终止:', e);
  process.exitCode = 2;
});
