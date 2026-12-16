# 业务流程操作记录

> 全部操作用「真实浏览器 + 真实后端 + 真实 MySQL」完成，截图位于 `docs/screenshots/`。
> 自动化脚本：`scripts/ui-smoke-test.mjs`（24 项断言全部通过）；接口层另有 `scripts/api-smoke-test.mjs`（42 项断言）。

## 1. 主流程（7 步，学生 → 审核员 → 管理员 → 学生 → 管理员）

| 步骤 | 角色 | 页面 | 操作 | 状态变化 | 截图 |
|---|---|---|---|---|---|
| 0 | — | `/login` | 未登录访问 `/activities` 被重定向到 `/login?redirect=/activities` | — | `01-login.png` |
| 1 | 学生 | `/dashboard` | student01 登录，看到工作台 4 个指标卡 + 我的待办 + 快捷入口 | — | `02-dashboard-student.png` |
| 2 | 学生 | `/activities` | 打开「我的活动」，6 条单据，可按关键字/状态/类别/时间筛选 | — | `03-activity-list-student.png` |
| 3 | 学生 | `/activities/create` | 填写活动信息 + 经费明细（明细合计必须等于申请金额）→ 保存并提交 | `DRAFT → PENDING_REVIEW` | `05-activity-form.png` |
| 4 | 审核员/管理员 | `/approvals/review` | 打开审核弹窗，填写意见后「通过」 | `PENDING_REVIEW → PENDING_FUND` | `11-approval-review.png` |
| 5 | 管理员 | `/approvals/fund` | 输入批准金额（默认 = 申请金额，不得超过申请额/上限/余额）→ 批准 | `PENDING_FUND → APPROVED` | `10-approval-fund.png` |
| 6 | 学生 | `/activities/:id` | 点「开始活动」（开始前 24h 内可点） | `APPROVED → IN_PROGRESS` | `04-activity-detail.png` |
| 7 | 学生 | `/activities/:id` | 点「结束并提交结项」，填实际支出（≤ 批准金额）、票据张数、总结 | `IN_PROGRESS → PENDING_SETTLEMENT` | `04-activity-detail.png` |
| 8 | 管理员 | `/approvals/settlement` | 查看票据信息后「通过」 | `PENDING_SETTLEMENT → SETTLED` | `12-approval-settlement.png` |

接口层同一流程的断言（`api-smoke-test.mjs`）：

```
PASS | 提交申请 DRAFT->PENDING_REVIEW
PASS | 审核通过 -> PENDING_FUND
PASS | 经费批准 -> APPROVED
PASS | 开始活动 -> IN_PROGRESS
PASS | 结束并提交结项 -> PENDING_SETTLEMENT
PASS | 结项审批通过 -> SETTLED
PASS | 状态日志留痕条数 | 期望=7 实际=7 | DRAFT->PENDING_REVIEW->PENDING_FUND->APPROVED->IN_PROGRESS->PENDING_SETTLEMENT->SETTLED
PASS | 审批记录条数 | 期望=3 实际=3 | REVIEW,FUND,SETTLE
```

## 2. 异常分支①：经费超额驳回

| 步骤 | 角色 | 操作 | 结果 |
|---|---|---|---|
| 1 | 学生 | 提交申请金额 5200 元的活动（超出单次上限 5000） | 提交成功，进入 `PENDING_FUND` |
| 2 | 管理员 | 在经费审批页点「批准」，金额填 5200 | 后端返回 **42200 经费超额**，前端高亮提示，状态不变 |
| 3 | 管理员 | 改为点「超额驳回」，原因填「超出单次活动上限 5000 元」 | 状态 `PENDING_FUND → FUND_REJECTED`，预算**不占用** |
| 4 | 学生 | 修改金额后重提 | `FUND_REJECTED → PENDING_FUND` |

接口断言：

```
PASS | 批准额超单次上限 -> 42200
PASS | 经费超额驳回 -> 200
PASS | 驳回后状态 | 期望=FUND_REJECTED 实际=FUND_REJECTED
PASS | 经费驳回不填原因 -> 40001
```

页面截图：`10-approval-fund.png`（含"异常分支①"橙色提示条与额度校验列）。

## 3. 异常分支②：活动取消

| 场景 | 操作 | 结果 |
|---|---|---|
| 学生取消草稿 | 详情页「取消活动」→ 二次确认 → 原因选填 | `DRAFT → CANCELLED` |
| 管理员取消已批准活动 | 详情页「取消活动」→ 必须填写原因 | `APPROVED → CANCELLED`，并**释放已占用预算** |
| 管理员取消不填原因 | 直接提交 | 返回 **40001**「管理员取消活动必须填写原因」 |

预算释放的实测（辩论社）：

```
取消前 budget_used = 6800.00（批准 5000 + 已结项 1800）
取消后 budget_used = 1800.00（释放 5000）
接口断言：PASS | 取消后释放占用预算 | 期望=1800 实际=1800
```

## 4. 统计指标

`docs/screenshots/13-statistics-admin.png`（管理员，本年）：

| 指标 | 页面值 | 说明 |
|---|---|---|
| 经费使用率（核心） | **27.75%** | 实际支出 33,300.00 / 预算总额 120,000.00 |
| 预算占用率 | 12.75% | 在途占用 15,300.00 / 120,000.00 |
| 活动总数 | 23 个 | 已结项 9 个 |
| 申请通过率 | 95.00% | 19/20（种子数据中 1 条审核驳回） |
| 平均审批时长 | 20.95 小时 | 按 REVIEW 步骤计算 |
| 各社团经费使用率 | 街舞社 77.33% 最高、青协 10.4% 最低 | 进度条 + 百分比 |
| 社团排名 Top5 | 街舞社 11,600 → 科创社 9,300 → 摄影社 4,200 → 篮球社 3,800 → 青协 2,600 | 横向条形图 |
| 月度趋势 | 06:2 07:2 08:2 09:3 10:3 11:4 | 折线图，近 6 个月补零（12 月的 7 条不在窗口内） |
| 状态分布 | 草稿 1、待审核 1、审核驳回 1、待经费审批 2、经费超额驳回 3、已批准 1、执行中 2、待结项 1、已结项 9、已取消 2 | 环形图 + 图例，10 类齐全 |

学生视角（`06-statistics-student.png`）：经费使用率 21.00%，实际 4,200.00 / 本社团预算 20,000.00，
活动总数 3、通过率 100%、平均审批 22 小时，只统计本人数据 —— 与管理员视角不同，验证了统计数据范围隔离。

## 5. 权限与越权验证

| 场景 | 预期 | 实测 |
|---|---|---|
| 未登录访问 `/activities` | 跳登录并带 `redirect` | ✔ `/login?redirect=/activities` |
| 学生访问他人单据 `/activities/2` | 40300 | ✔ |
| 学生调用审核接口 | 40300 | ✔ |
| 学生访问 `/users` | 前端跳 `/403`，接口返回 40300 | ✔ `08-403.png` |
| 审核员跨社团访问 | 40300 | ✔ |
| 审核员菜单 | 有「待我审核」，无「经费审批」 | ✔ 菜单文本比对 |
| 学生菜单 | 有「活动管理/结项报销/数据统计」，无审批类 | ✔ |
| 管理员菜单 | 工作台/活动/待我审核/经费审批/结项审批/结项报销/统计/社团/用户 | ✔ `09-dashboard-admin.png` |
| 任何人审批自己单据 | 40300「任何人不得审批自己提交的单据」 | ✔（Service 层 `assertNotSelf`） |

## 6. 重复提交与并发

| 场景 | 结果 |
|---|---|
| 连续两次调用 `/submit` | 第二次 `40900 当前状态 待审核 不允许流转到 待审核` |
| 双人同时审批同一单 | 乐观锁条件更新影响行数 0 → `40901 操作冲突，请刷新后重试` |
| 重复结项 | `settlement.activity_id` 唯一索引 → `40901 该活动已存在结项单` |

前端配合：所有提交按钮 `:loading` + `:disabled`，请求结束 `finally` 复位。

## 7. 对账（数据库层）

```sql
-- 明细合计 = 申请金额
SELECT COUNT(*) FROM (SELECT a.id FROM activity a JOIN activity_item i ON i.activity_id=a.id
  GROUP BY a.id,a.apply_amount HAVING SUM(i.amount)<>a.apply_amount) t;   -- 0

-- 预算占用与单据聚合一致
SELECT c.name, c.budget_used, IFNULL(x.used,0) FROM club c LEFT JOIN (...聚合...) x ON x.club_id=c.id;
-- 6 个社团全部一致
```
