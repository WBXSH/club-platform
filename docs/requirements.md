# G01 需求基线

> 与任务书 §2/§3/§7 一致。本文件是课程设计报告的"需求基线"，表结构、状态机、接口清单以本文件与代码为准。

## 1. 角色与数据范围

| code | 名称 | 数据范围 | 账号 |
|---|---|---|---|
| `STUDENT` | 学生 | 仅本人创建的单据；统计口径为本人在本社团的数据 | student01~06 |
| `REVIEWER` | 审核员（指导老师） | 所指导社团（`club.advisor_user_id`）∪ 本人所属社团（`sys_user.club_id`） | teacher01~03 |
| `ADMIN` | 管理员（团委/财务） | 全平台 | admin01~03 |

**账号注册规则（v1.2 新增）**

| 角色 | 注册方式 | 注册后状态 | 说明 |
|---|---|---|---|
| `STUDENT` | 公开自助注册 `/register` | `1` 启用 | 注册即用，自动登录 |
| `REVIEWER` | 公开自助注册 `/register`（顶部切换为审核员） | `2` 待审核 | 老师无学号；管理员审批前无法登录 |
| `ADMIN` | **仅已登录管理员**通过 `/api/users/admins` 创建 | `1` 启用 | 不开放自助注册；非管理员调用返回 `40300` |

`sys_user.status` 三态：`0` 禁用 / `1` 启用 / `2` 待审核（复用原字段，不新增列）。
审核员审批：通过 → `2→1`；驳回 → `2→0`（用户名不释放，防止刷号），并写 `status_log(biz_type=USER)`。

**硬性规则**

1. 任何人不得审批自己提交的单据（`activity.applicant_id != currentUserId`），违反返回 `40300`。
2. 学生访问/操作他人单据一律 `40300`。
3. 审核员只能处理所指导社团的单据，跨社团访问返回 `40300`。
4. 前端菜单与路由守卫只做体验优化，**真正的权限校验在后端拦截器 + Service 数据范围校验**。

> 一名审核员可指导多个社团，因此数据范围用 `club.advisor_user_id = 当前用户` 判定，
> 而不是只看 `sys_user.club_id`（该字段只表示"主属社团"）。

## 2. 菜单（按角色渲染）

| 菜单 | 路径 | STUDENT | REVIEWER | ADMIN |
|---|---|---|---|---|
| 工作台 | `/dashboard` | ✔ | ✔ | ✔ |
| 活动管理（我的活动 / 全部活动） | `/activities` | ✔ | ✔ | ✔ |
| 待我审核 | `/approvals/review` | — | ✔ | ✔ |
| 经费审批 | `/approvals/fund` | — | — | ✔ |
| 结项审批 | `/approvals/settlement` | — | — | ✔ |
| 结项报销 | `/settlements` | ✔ | — | ✔ |
| 数据统计 | `/statistics` | ✔ | ✔ | ✔ |
| 社团管理 | `/clubs` | — | — | ✔ |
| 用户管理 | `/users` | — | — | ✔ |
| 个人中心 | `/profile` | ✔ | ✔ | ✔ |

## 3. 路由表

| 路径 | 组件 | meta | 说明 |
|---|---|---|---|
| `/login` | `login/index.vue` | `{public:true, title:'登录'}` | 懒加载 |
| `/register` | `register/index.vue` | `{public:true, title:'注册'}` | 懒加载；顶部切换「学生 / 审核员」；已登录访问自动跳工作台 |
| `/` | `layout/index.vue` | — | 侧边栏 + 顶栏 + 面包屑 + `<router-view>` |
| `/dashboard` | `dashboard/index.vue` | `{title:'工作台', icon:'HomeFilled'}` | 默认首页 |
| `/activities` | `activity/list.vue` | `{title:'活动管理', roles:[STUDENT,REVIEWER,ADMIN]}` | 多条件分页 |
| `/activities/create` | `activity/form.vue` | `{title:'发起申请', roles:[STUDENT], hidden:true}` | 新增 |
| `/activities/:id` | `activity/detail.vue` | `{title:'活动详情', roles:[...], hidden:true}` | 动态路由 |
| `/activities/:id/edit` | `activity/form.vue` | `{title:'编辑申请', roles:[STUDENT], hidden:true}` | 与 create 复用同一组件 |
| `/approvals/review` | `approval/review.vue` | `{roles:[REVIEWER,ADMIN]}` | 待我审核 |
| `/approvals/fund` | `approval/fund.vue` | `{roles:[ADMIN]}` | **异常分支① 经费超额驳回** |
| `/approvals/settlement` | `approval/settlement.vue` | `{roles:[ADMIN]}` | 结项审批 |
| `/settlements` | `settlement/list.vue` | `{roles:[STUDENT,ADMIN]}` | 结项报销 |
| `/statistics` | `statistics/index.vue` | `{roles:[...]}` | 统计看板 |
| `/clubs` | `club/index.vue` | `{roles:[ADMIN]}` | 社团管理 |
| `/users` | `user/index.vue` | `{roles:[ADMIN]}` | 用户管理 |
| `/profile` | `profile/index.vue` | `{title:'个人中心'}` | 所有角色 |
| `/403` | `error/403.vue` | `{public:true}` | 角色不足时跳转 |
| `/:pathMatch(.*)*` | `error/404.vue` | `{public:true}` | 404 兜底 |

全部 views 均为 `() => import(...)` 懒加载；布局与统计页同样懒加载。

## 4. 状态机（10 个状态）

```mermaid
stateDiagram-v2
    [*] --> DRAFT
    DRAFT --> PENDING_REVIEW: 提交申请(学生)
    PENDING_REVIEW --> PENDING_FUND: 审核通过(审核员/管理员)
    PENDING_REVIEW --> REVIEW_REJECTED: 审核驳回
    REVIEW_REJECTED --> PENDING_REVIEW: 修改后重提
    PENDING_FUND --> APPROVED: 经费批准(管理员)
    PENDING_FUND --> FUND_REJECTED: 超额/预算不足/事由不充分
    FUND_REJECTED --> PENDING_FUND: 调整金额重提
    APPROVED --> IN_PROGRESS: 开始活动(开始前 24h 内)
    IN_PROGRESS --> PENDING_SETTLEMENT: 结束并提交结项
    PENDING_SETTLEMENT --> SETTLED: 结项通过
    PENDING_SETTLEMENT --> IN_PROGRESS: 结项驳回
    DRAFT --> CANCELLED: 学生取消
    REVIEW_REJECTED --> CANCELLED: 学生取消
    FUND_REJECTED --> CANCELLED: 学生取消
    PENDING_REVIEW --> CANCELLED: 管理员取消
    PENDING_FUND --> CANCELLED: 管理员取消
    APPROVED --> CANCELLED: 管理员取消(释放预算)
    IN_PROGRESS --> CANCELLED: 管理员取消(释放预算)
    SETTLED --> [*]
    CANCELLED --> [*]
```

流转规则表见任务书 §3.3，实现位于 `ActivityServiceImpl` 的 `submit / review / fundApprove / start / finish / cancel`
与 `SettlementServiceImpl.audit`。所有流转统一走：

```java
UPDATE activity SET status = ?, version = version + 1
 WHERE id = ? AND status = ? AND version = ? AND deleted = 0
```

影响行数为 0 一律返回 `40901`（并发冲突），非法状态组合返回 `40900` 且 message 为
「当前状态 X 不允许流转到 Y」。

## 5. 统计指标口径

| 指标 | 公式 | 实现 |
|---|---|---|
| 经费使用率（核心） | `SUM(actual_amount of SETTLED) / SUM(club.budget_total) × 100%` | `StatisticsMapper.selectActivityAgg` + `selectTotalBudget` |
| 预算占用率 | `SUM(approved_amount) WHERE status IN (APPROVED,IN_PROGRESS,PENDING_SETTLEMENT) / SUM(budget_total)` | 同上 |
| 活动总数/状态分布 | `COUNT(*) GROUP BY status`，10 个状态补零 | `selectStatusDistribution` |
| 申请通过率 | `审核通过数 / 已审核数`（`approval_record.step='REVIEW'`） | `selectApproveStat` |
| 各社团经费排名 | 按 `actual_amount` 降序 Top5 | `selectFundByClub` + 前端排序截断 |
| 月度活动趋势 | 按 `DATE_FORMAT(start_time,'%Y-%m')`，近 6 月补零 | `selectTrend` + `StatisticsServiceImpl.trend` |
| 平均审批时长 | `AVG(TIMESTAMPDIFF(HOUR, 提交时间, 审核时间))`，提交时间取 `status_log` 首次进入 `PENDING_REVIEW` | `selectAvgApprovalHours` |

> **分母口径注意**：`SUM(club.budget_total)` 是对"范围内社团"求和，不是对"已结项活动行"求和。
> 早期验证时若把 club 表 join 到活动行上再求和，会把预算重复累加（本项目的统计 SQL 用独立子查询避免该问题）。

时间范围：`month/quarter/year` 只限制**起始时间**（本年 1 月 1 日至今），
`custom` 按前端传入的起止日期精确过滤。这样"开始时间在未来"的已排期活动仍会计入总量。

## 6. 与原始需求书的差异说明

| # | 差异 | 原因 |
|---|---|---|
| 1 | 新增 `POST /api/activities/{id}/resubmit`，与 `/submit` 等价 | §3.3 流转表点名 `/resubmit`，§6.3 接口表只列 `/submit`；两者都实现以同时满足 |
| 2 | 新增 `PUT /api/auth/profile` | §7.3 个人中心要求"资料编辑"，§6.3 未列该接口 |
| 3 | 新增 `GET /api/dict`（全量字典） | 前端一次拉取并缓存，减少请求数 |
| 4 | 新增 `/403` 路由与 `error/403.vue` | 守卫按 §7.2 第 4 条跳 `/403` |
| 5 | `ActivityFormDialog` 的 emit 由 `success` 改为 `submit(payload)` | 组件规范要求"不含业务请求"，请求由父页面发出，`success` 语义无法在组件内产生 |
| 6 | 学生数据范围实现为"仅本人" | §2.2 硬性规则「学生访问他人单据一律 40300」与 §2.1「本社团公开数据」冲突，取硬性规则 |
| 7 | 新增 `ActivityFormFields.vue`（第 9 个组件） | 新增/编辑共用同一表单体，避免 `form.vue` 与 `ActivityFormDialog.vue` 重复代码 |
| 8 | 结项审批 `action` 接受 `PASS/REJECT`，兼容 `APPROVE/REJECT` | §3.3 用 PASS，`ActionEnum` 内部用 APPROVE，做兼容映射 |
| 9 | `FUND_REJECTED` 重提的"金额已下调"校验 | 未持久化历史申请额，改为校验当前金额已 ≤ 单次上限且 ≤ 剩余预算（等价的可批性判定） |

## 7. 变更记录

### 7.1 Redis 接入（由组员完成后端改造）

后端新增 Redis / Redisson 相关能力，前端相应调整：

| 变更 | 文件 | 说明 |
|---|---|---|
| 新增依赖 | `backend/pom.xml` | `spring-boot-starter-data-redis`、`redisson-spring-boot-starter`、`transmittable-thread-local` |
| 新增配置 | `backend/src/main/resources/application.yml` | `spring.data.redis` 指向 `127.0.0.1:6379` |
| 新增常量 | `common/constant/RedisCacheConstant.java` | `LOCK_USER_REGISTER_KEY` 等 |
| 新增布隆过滤器 | `config/RBloomFilterConfiguration.java` | 用户/社团注册防穿透，`tryInit(1e8, 0.001)` |
| 上下文改造 | `security/UserContext.java` | 改用 Alibaba TTL `TransmittableThreadLocal`，新增 `userName()` |
| 新增错误码 | `common/ResultCode.java` | `USER_SAVE_ERROR(40101)` |
| 注册改造 | `service/impl/AuthServiceImpl.java` | 布隆过滤器初筛 + Redisson 分布式锁 |

### 7.2 注册链路的三处缺陷与修复

对接前端注册页时，用真实请求验证发现注册链路不可用，已修复：

| # | 位置 | 原实现 | 问题 | 修复 |
|---|---|---|---|---|
| 1 | `AuthServiceImpl.register()` | `bloomFilter.contains(UserContext.userName())` | 注册是匿名接口，此时没有登录用户，`UserContext.userName()` 直接抛 40100 —— **注册必然失败** | 改为 `dto.getUsername()` |
| 2 | `AuthServiceImpl.hasUsername()` | `if (hasUsername) throw notFound`，且忽略入参 | 判断取反：**用户存在时反而报"用户不存在"**，`me/修改资料/改密码` 全部误判 | 改为 `if (!contains)` 时回落查库，查不到才抛；命中查库则回填过滤器 |
| 3 | `AuthServiceImpl.register()` | `lock.tryLock()` 无超时、无 `finally` 释放 | 锁泄漏，同名注册 30s 内（或看门狗期间）持续失败 | `tryLock(3, 10, SECONDS)` + `finally` 中 `isHeldByCurrentThread()` 后 `unlock()` |

另补两项配套改动：

| 改动 | 原因 |
|---|---|
| 新增 `config/BloomFilterWarmUpRunner.java` | 布隆过滤器只覆盖 `register()` 写入的用户名；`seed.sql` 直接写库的 12 个账号不在过滤器中，会被判为"不存在"。启动时按 id 分页把 `sys_user` 已有用户名全部预热 |
| `WebMvcConfig` 白名单新增 `/api/clubs/options` | 注册页需要社团下拉，而该接口原需登录；返回值只有 id/名称/类别，无敏感信息 |

验证结果：种子账号 `/auth/me` 200、匿名 `clubs/options` 返回 6 个社团、注册 200、重复注册 40901、
参数非法 40001、修改资料 200、注册即登录进入工作台（浏览器 E2E 11/11 通过）。

### 7.3 历史建议项的落实情况

| 项 | 原状 | 处理结果 |
|---|---|---|
| `application-dev.yml` | 原配置带明文默认口令 | **已去掉默认值**，本地通过环境变量 `DB_PASSWORD` 注入；仓库中不保留任何真实口令 |
| `application.yml` 的 Redis 地址 | 固定 `127.0.0.1:6379` | **已改为** `${REDIS_HOST:127.0.0.1}` / `${REDIS_PORT:6379}`，并加 2s 超时，便于容器化 |
| `RedisCacheConstant` 的 key 前缀 | `short-link:lock_user-register:` | **已统一为** `club-platform:`，不再残留其他项目前缀 |

### 7.4 三角色注册与审核（v1.2）

| 变更 | 位置 | 说明 |
|---|---|---|
| 新增 | `enums/UserStatus.java` | 账号三态：0 禁用 / 1 启用 / 2 待审核 |
| 新增 | `dto/ReviewerRegisterDTO.java`、`dto/AdminCreateDTO.java`、`dto/UserAuditDTO.java` | 审核员注册、管理员创建、审批入参 |
| 新增 | `service/impl/UserRegistrar.java` | 学生/审核员/管理员三条创建路径共用：布隆初筛 + 分布式锁 + 落库 + 回填 |
| 新增 | `POST /api/auth/register/reviewer`（公开） | 审核员注册，落库 `status=2` |
| 新增 | `GET /api/users/pending-reviewers`（ADMIN） | 待审核的审核员申请 |
| 新增 | `PUT /api/users/{id}/audit`（ADMIN） | 审批：APPROVE→启用 / REJECT→禁用（驳回必填原因） |
| 新增 | `POST /api/users/admins`（ADMIN） | 创建管理员，直接启用；非管理员 40300、匿名 40100 |
| 修改 | `AuthServiceImpl.login()` | `status=2` 返回 40300「账号待管理员审核」，不再笼统提示"已被禁用" |
| 修改 | `OperationLogService` | 新增 `logUser()`，写 `status_log(biz_type=USER)` |
| 修改 | `WebMvcConfig` | 白名单新增 `/api/auth/register/reviewer` |
| 修改 | `database/schema.sql` | `sys_user.status` 注释改为三态（无结构变更，`k8s/01-configmap.yaml` 已重新生成） |
| 前端 | `views/register/index.vue` | 顶部「我是学生 / 我是指导老师」切换；审核员模式隐藏学号、显示"拟指导社团"与审批提示；提交后不自动登录，提示等待审核并回登录页 |
| 前端 | `views/user/index.vue` | 新增「审核员申请」页签（带待办数）、「新增管理员」弹窗；用户列表对 `status=2` 显示"待审核"标签而非开关 |
| 前端 | `views/login/index.vue` | 登录失败补 `catch`，消除控制台的未处理 Promise 拒绝 |

**接口行为验证（15 项，脚本 `scripts/ui-role-register-test.mjs` 16/16 + 接口冒烟）**

| # | 场景 | 结果 |
|---|---|---|
| 1 | 审核员注册 | 200，`status=2`，`statusLabel=待审核` |
| 2 | 待审核账号登录 | 40300「账号待管理员审核，审核通过后才能登录」 |
| 3 | 待审核列表 | 200，包含该申请 |
| 4 | 驳回不填原因 | 40001「驳回必须填写原因」 |
| 5 | 审批通过 | 200，该行从待审核列表移除 |
| 6 | 通过后登录 | 200，`role=REVIEWER` |
| 7 | 审核员访问管理员接口 | 40300 |
| 8 | 学生创建管理员 | 40300 |
| 9 | 匿名创建管理员 | 40100 |
| 10 | 管理员创建管理员 | 200，`role=ADMIN`，`status=1` |
| 11 | 新管理员登录并访问用户列表 | 200 |
| 12 | 重复用户名注册审核员 | 40901「用户名已被注册」 |
| 13 | 驳回后再登录 | 40300「账号已被禁用，请联系管理员」 |

### 7.5 结项/经费审批链路的问题修复（v1.3，代码评审后）

评审提出的 7 条整改项，逐条核对结果如下（**先复现、再修、后回归**）：

| # | 评审意见 | 核对结论 | 处理 |
|---|---|---|---|
| 1 | 结项驳回后旧结项单为 REJECT，唯一索引导致无法重新提交 | **属实（阻断性缺陷）** | 复现：`POST /activities/16/finish` → `40901 该活动已存在结项单`。改为**复用原单**：REJECT 时 `resetRejectedToPending` 原地恢复为 PENDING 并覆盖材料，PENDING/PASS 时仍拒绝重复提交 |
| 2 | `decreaseBudgetUsed` 没判断 `budget_used >= diff`，预算可能为负 | **半属实**：SQL 本来就有该条件（`ClubMapper` 第 24–26 行），真正的问题是**调用方忽略了返回行数**，护栏失效时预算静默不释放 → 账实不符 | 结项通过、管理员取消两处均校验 `rows == 0` 并抛 `40900` 回滚 |
| 3 | settlement 无版本号，重复审批会覆盖 | **属实（TOCTOU）** | 未加 `version` 列（避免迁移），改用 **status 做 CAS**：`UPDATE settlement ... WHERE id=? AND status='PENDING'`，影响行数 0 → `40901` |
| 4 | `settlement.getActualAmount()` 可能为 null → NPE | **属实** | 审批入口增加非空校验并提示重新提交 |
| 5 | `parseAuditAction` 报错文案与兼容逻辑不一致 | **属实（小）** | 文案改为「action 支持 PASS / APPROVE 或 REJECT」 |
| 6 | `getClubAdvisor` 每次查库，建议缓存 | **不采纳** | 主键单条查询，且仅详情接口调用；club 会被管理员修改，加缓存需处理失效，收益低于复杂度 |
| 7 | 附件用逗号分隔 URL 会误拆，建议改 JSON 数组 | **不采纳（本期）** | 属于存储格式变更，需同时改 seed 数据与前端；已记录为已知限制（URL 不含逗号时无影响） |

同轮采纳的性能/并发优化：

| 项 | 改动 |
|---|---|
| 单号并发 | `NoGeneratorServiceImpl` 改为 **Redis INCR**（`g01:seq:activity:{yyyyMMdd}`），当日首次取号用库中最大序号初始化，Redis 不可用回落 DB max+1 |
| 字典频繁查库 | `DictServiceImpl` 增加进程内 5 分钟 TTL 缓存（`evictAll()` 可主动失效），不引入额外依赖 |
| CSV 大结果集内存 | `GET /api/activities/export` 改为 **StreamingResponseBody** 流式输出，按 100 条一页边查边 flush；异步线程内显式传递 `UserContext` |
| 明细逐条插入 | `ActivityItemMapper.insertBatch` 单条 SQL 批量写，新增/编辑共用 |

**验证（真实执行）**

| 场景 | 修复前 | 修复后 |
|---|---|---|
| 驳回后重新提交结项 | `40901 该活动已存在结项单` | `200`，结项单 id=5 回到 `PENDING`，actual 更新为 2400 |
| 再次审批 | — | `40900 当前活动状态 已结项 不允许结项审批`（活动 CAS 先拦），结项单 CAS 为第二道闸 |
| 结项通过后的预算 | — | 青协 `budget_used` 8100 → 8000（释放 2500-2400=100），与批准/实际差额一致 |
| CSV 导出 | 全量拼 String | `200 text/csv`，24 行数据，BOM + 表头 + 逐行输出正常 |
| 回归 | — | 接口冒烟 42/42、全站 E2E 24/24、三角色注册 16/16、学生注册 11/11，控制台零错误 |

> 测试过程中改动的业务数据（活动 16、结项单 5、青协预算）已用 mysqldump 备份还原，库回到测试前状态。

### 7.6 异步上下文与流式导出的加固（v1.3.1）

**① TTL 异步上下文接线**

项目用 `TransmittableThreadLocal` 保存 `UserContext`，但 **TTL 不会自动传值**：
只有任务被 `TtlRunnable` 包装、线程池被 `TtlExecutors` 包装、或挂了 `TtlAgent` 时才生效。
Spring MVC 的 `StreamingResponseBody` 提交到普通 `ThreadPoolTaskExecutor`，子线程里 `UserContext` 是空的。

```java
// WebMvcConfig#configureAsyncSupport —— 让异步执行器走 TTL 包装
configurer.setTaskExecutor(new TaskExecutorAdapter(TtlExecutors.getTtlExecutor(executor)));
configurer.setDefaultTimeout(120_000);
```

`ActivityController#export` 因此不再手工 `UserContext.set/clear`，登录态由 TTL 自动传递。
> 注意：以后用 `@Async` 时，其执行器也要同样包一层，否则同样丢上下文。

验证：管理员导出 200 且数据完整（异步线程能取到用户）；学生/未登录分别返回 40300/40100 的 JSON；
导出后紧接着用另一个账号请求 `/auth/me` 仍是本人（无串号、无残留）。

**② 流式导出的三个加固**

| 风险 | 原实现 | 现在 |
|---|---|---|
| 中途异常导致"半 CSV 半 JSON" | 先写 BOM/表头再查第一页，第一页就出错时响应已提交，全局异常处理器再追加 JSON | **先准备、后落笔**：字典标签与第一页数据都在写任何字节之前完成，失败仍可正常返回 JSON |
| 已落笔后异常 | 无处理 | 一旦开始写，异常只记日志并抛 `IOException` 中断流，绝不回填 JSON |
| IO 异常被吞 | `PrintWriter` 会吞掉 `IOException` 只置错误位，客户端断开无法感知 | 改用 `BufferedWriter`，IO 异常正常抛出，及时停止后续查库 |
| 资源释放 | `finally` 只 flush | 仍然只 flush、**不 close**：response 输出流由 Servlet 容器关闭，自己 close 后 Spring 还会 `flushBuffer`，易抛二次关闭异常 |
| 超大导出 | 无限翻页 | 上限 500 页 × 100 = 5 万行，超出截断并 `log.warn` |

实测：`200 text/csv`，24 行数据，13 列，前 3 字节 `EF BB BF`（UTF-8 BOM，Excel 不乱码），耗时 13 ms。

**③ 字典缓存（用户完善版）**

字典缓存保留并增强为 **按 dictType 加锁防击穿 + 双检 + 不可变快照 + 5 分钟 TTL**，
`evictAll()` 可整体失效；`listAll()` 内层 List 也做了 `List.copyOf`，避免调用方误改缓存。

**④ 冒烟脚本改为自包含**

原「管理员取消」用例直接操作种子单据（活动 5），跑第二次会因状态已变而失败。
改为**自建一条已批准活动**再取消，并断言社团预算退回 1000，脚本可反复执行且不污染种子数据。
### 7.7 忘记密码改为手机验证码（v1.4）

原「忘记密码」只弹一句提示（联系管理员重置），现改为 **手机号 + 短信验证码自助重置**，
并且**不依赖企业级短信服务**（个人开发者拿不到企业认证的短信签名）。

**接口（均为匿名，已加入拦截器白名单）**

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/auth/sms/send` | 入参 `{username, phone}`，校验通过后发送 6 位验证码 |
| POST | `/api/auth/password/reset` | 入参 `{username, phone, code, newPassword}`，校验验证码后重置 |

**为什么同时校验「用户名 + 手机号」**：`sys_user.phone` 没有唯一约束，只凭手机号无法定位唯一账号；
同时也能避免用手机号探测账号是否存在。

**短信通道设计（可插拔，不绑定厂商）**

| provider | 行为 | 适用 |
|---|---|---|
| `log`（默认） | 不真实发送，只打日志；配合 `g01.sms.debug=true` 把验证码放在 `data.devCode` 回传前端 | 课程演示 / 本地联调 |
| `http` | 把 `{phone, code, ttl, template}` POST 到 `g01.sms.http.url`（可选 Bearer Token） | 任意个人可用网关、自建转发 |

新增实现只需加一个 `SmsSender` 实现类并配置 `g01.sms.provider`，业务代码不改。

**安全设计**

| 项 | 做法 |
|---|---|
| 验证码 | 6 位 `SecureRandom`，Redis 存储，TTL 300 秒 |
| 重发节流 | 60 秒内不可重复获取（Redis 标记） |
| 错误限制 | 最多错 5 次，超过后必须重新获取验证码 |
| 一次性 | 重置成功后立即删除验证码与计数 |
| 脱敏 | 日志与接口不返回手机号明文；验证码只在 debug 模式回传 |
| 状态校验 | 「待审核」「已禁用」账号不允许自助重置 |

**配置（`application.yml`，均可被环境变量覆盖）**

```yaml
g01:
  sms:
    provider: ${SMS_PROVIDER:log}
    debug: ${SMS_DEBUG:false}      # dev profile 打开；生产必须 false
    code-ttl-seconds: 300
    resend-interval-seconds: 60
    max-attempts: 5
    http:
      url: ${SMS_HTTP_URL:}
      token: ${SMS_HTTP_TOKEN:}
      template: ${SMS_HTTP_TEMPLATE:}
```

**前端**：新增 `/forgot` 页面（`views/forgot/index.vue`），登录页「忘记密码？」改为跳转该页；
含 60 秒倒计时、验证码自动填入（仅 debug）、重置成功回登录页并预填用户名。

**顺带修复**：登录密码错误返回 40100 时，拦截器原来会执行 `toLogin()` 触发**整页刷新**，
导致错误提示一闪而过、输入内容丢失。现改为「登录接口的 40100 只提示不跳转」，其余 40100 仍跳登录。

**验证**（`scripts/ui-forgot-test.mjs`，11/11 通过）

| 场景 | 结果 |
|---|---|
| 未填用户名/手机号点获取验证码 | 前端校验拦截 |
| 发送验证码 | 200，debug 下回传 `devCode`，前端自动填入并开始 60 秒倒计时 |
| 立刻重发 | 40001「请 60 秒后再试」 |
| 错误验证码 | 40001「验证码错误，还可尝试 4 次」 |
| 正确验证码 | 200，一次性消费（重复使用 → 40001 已过期） |
| 新密码登录 / 旧密码登录 | 200 / 40100 |
| 用户名与手机号不匹配 | 40001 |

### 7.8 一次数据还原事故与整改（运维）

做上面的测试时，我用 `mysqldump` 备份后还原，**漏掉了 `activity_item` 表**：
还原 `activity` 后自增 id 被重置，旧明细"挂"到了 id 复用的新活动上，
表现为「明细合计 ≠ 申请金额」（如活动 31 的明细合计 2200，而申请额 1000）。

- **检出方式**：接口冒烟里「管理员取消已批准活动」失败 → 追查发现 submit 报「经费明细合计不一致」
- **修复**：删除测试活动（级联删明细）+ 清理孤儿明细，复核 `sum_mismatch = 0`
- **整改**：新增 `scripts/backup-db.sh`（固定备份 8 张表，含 activity_item）与
  `scripts/cleanup-test-data.sh`（清理测试单据并复核合计一致性），避免同类问题再发生
### 7.9 接入阿里云短信认证（PNVS）（v1.5）

**为什么选它**：2025-06 起阿里云/腾讯云短信签名报备不再接受个人自用资质，个人开发者走不通"短信服务(dysmsapi)"；
而「号码认证服务 → 短信认证(PNVS)」明确面向个人实名账号，**无需企业资质、无需自建签名模板**（系统赠送一套）。

**实现**

| 变更 | 说明 |
|---|---|
| `pom.xml` | 新增 `com.aliyun:dypnsapi20170525:2.0.0` |
| `SmsSender` 接口 | `send` 由 `void` 改为**返回本次实际下发的验证码**：阿里云 SDK 2.0.0 的 `SendSmsVerifyCode` 没有自定义验证码参数（无 `Code`），只能 `returnVerifyCode=true` 由阿里云生成并回传 |
| `AliyunPnvsSmsSender` | 新增通道实现，`provider=aliyun-pnvs`；调用 `SendSmsVerifyCode` 并把回传的验证码交给上层 |
| `LogSmsSender` / `HttpSmsSender` | 同步改为返回原样验证码 |
| `PasswordResetServiceImpl` | 改为"**先发送、再落缓存**"，以 `send()` 返回值为准写入 Redis；发送失败不占用节流窗口 |
| `application.yml` / `application-dev.yml` | 新增 `g01.sms.aliyun.*`；dev 的 `provider` 由写死 `log` 改为 `${SMS_PROVIDER:log}`（原来环境变量被覆盖，是个真实配置缺陷） |
| 错误提示 | 403 → 「短信通道未授权：请为 RAM 用户添加 AliyunDypnsFullAccess 权限」；`isv.*` → 提示核对签名/模板 |

**联调结果（2026-11-12）**

| 步骤 | 结果 |
|---|---|
| RAM 授权前 | `403 You are not authorized` → 提示「请为 RAM 用户添加 AliyunDypnsFullAccess 权限」 |
| 授权后首次调用 | `400 TemplateParam is mandatory` → 赠送模板含 `${code}`、`${min}` 两个变量，必须显式传 `TemplateParam` |
| 补上 `TemplateParam` 后 | **发送成功**，日志 `阿里云短信认证已发送 phone=<测试手机号> validMinutes=5`，`channel=aliyun-pnvs` |
| 用真实收到的验证码重置 | 200；新密码登录 200；旧密码登录 40100 |
| 错误验证码 | 40001「验证码错误，还可尝试 4 次」 |

**最终可用配置**

```ini
SMS_PROVIDER=aliyun-pnvs
ALIYUN_SMS_AK_ID=...
ALIYUN_SMS_AK_SECRET=...
ALIYUN_SMS_SIGN_NAME=<你的短信签名>     # 由环境变量提供，不入库
ALIYUN_SMS_TEMPLATE_CODE=<你的模板编号> # 由环境变量提供，不入库
SMS_DEBUG=true                         # 演示期可开（验证码回传前端自动填入）；正式使用改 false
```

> 注意：`ui-forgot-test.mjs` 会真的发一条短信。开着 `aliyun-pnvs` 时不要反复跑该脚本（会消耗套餐并向测试号码发短信）；跑自动化时请把 `SMS_PROVIDER` 切回 `log`。

**关键实现细节**

- 赠送模板的变量名固定为 `${code}` 和 `${min}`，发送时必须带：
  `TemplateParam={"code":"<6位>","min":"<有效期分钟>"}`
- 我们把自己的验证码通过 `TemplateParam` 传下去，再用 `returnVerifyCode=false`，保证「下发的码 = Redis 里存的码」，校验逻辑仍在自己手里。

**验证进展**

| 步骤 | 结果 |
|---|---|
| 用 RAM AK 初始化 SDK 客户端 | 成功（日志：`阿里云短信认证通道初始化完成`） |
| 调用 `SendSmsVerifyCode` | 请求真实到达阿里云，返回 **403 You are not authorized** —— 说明 AK 有效、网络与 SDK 正常，**仅缺 RAM 授权** |
| 错误提示可执行性 | 已改为「短信通道未授权：请为 RAM 用户添加 AliyunDypnsFullAccess 权限」 |
| 真实下发 | 待用户完成 RAM 授权 + 填入赠送的签名/模板后复测 |

**接入步骤（运维）**

1. RAM 控制台 → 该用户 → 添加权限 `AliyunDypnsFullAccess`
2. 号码认证服务控制台 → 短信认证 → 开通功能 → 复制**系统赠送**的签名名称与模板编号
3. 写入 `backend/.env.local`（已被 `.env.*` 忽略，不入库）：
   `ALIYUN_SMS_SIGN_NAME=...`、`ALIYUN_SMS_TEMPLATE_CODE=...`，并确认 `SMS_DEBUG=false`
4. 重启后端，`POST /api/auth/sms/send` 即可真实下发

> 安全提醒：AccessKey 只放本地 `.env.local`，不进代码、不进仓库；联调完成后建议在 RAM 控制台禁用并重建该 AK。

### 7.10 密码重置链路代码评审整改（v1.5.1）

对 `PasswordResetServiceImpl` 做了一轮逐行评审，7 条意见的核对与处理如下（**先复现、再修、后回归**）：

| # | 评审意见 | 核对结论 | 处理 |
|---|---|---|---|
| 1 | `increment` 与 `expire` 是两条命令，并发下只有首个线程设 TTL，计数键可能永不过期 | **属实**（线程 A INCR→1 后未 EXPIRE，线程 B INCR→2 不会再设过期） | 改为 **Lua 脚本一次执行** `INCR` + `EXPIRE`；仅当计数为 1 或 `TTL<0` 时补设，历史脏键也会被修复 |
| 2 | Redis 不受 `@Transactional` 管理，DB 回滚时验证码/限流标记已写入，状态不一致 | **属实**（设计缺陷） | 验证码清理、失败计数清理与 token 版本提升全部移到 **`afterCommit`**；DB 回滚时验证码仍可用，用户可重试 |
| 3 | `SecureRandom` 是否每次请求新建 | **无问题** | 保持 `private static final SecureRandom` 单例，不修改 |
| 4 | PNVS 通道 `returnVerifyCode=false`，代码却仍在接收 `verifyCode`，注释与实现矛盾 | **属实**（注释过期） | 统一为「本地生成验证码 + `TemplateParam` 下发 + 不回传」；回传值不一致只记 WARN，始终返回本地码 |
| 5 | 只有用户维度 60s 节流，缺少 IP 维度防刷，可批量遍历用户名刷短信费 | **属实** | 新增 **IP 分钟窗口限流**（默认 5 次/分，`SMS_IP_LIMIT_PER_MINUTE` 可调），在查库之前拦截 |
| 6 | 失败次数从 Redis 读出后直接比较，脏数据可能溢出/锁死 | **部分属实** | 「校验验证码 + 失败计数」合并为**单个 Lua 脚本**，锁定时直接返回，计数最多累加到上限；计数键 TTL 自动修复；即使键被写入异常大值，重新获取验证码即可清除 |
| 7 | 重置密码后旧 token 仍可继续使用 | **属实**（可选增强） | 新增 **token 版本号**：JWT 增加 `tv` 声明，Redis 保存每用户当前版本；重置成功版本 +1，旧 token 立即返回 `40100 密码已重置，请重新登录` |

**关键实现**

| 位置 | 改动 |
|---|---|
| `PasswordResetServiceImpl` | `INCR_WITH_TTL`、`VERIFY_CODE` 两个 Lua 脚本；`afterCommit` 清理；`checkIpLimit`；`TokenVersionStore.bump` |
| `security/TokenVersionStore` | 新增：版本读取（fail-open）/ 自增（带 TTL），避免「记录时间戳比较 iat」的秒级窗口 |
| `security/JwtUtil` | 签发时写入 `tv`，解析时还原 `tokenVersion` |
| `security/JwtInterceptor` | 校验 token 版本，低于当前版本直接 40100 |
| `AuthController` | 发码接口解析 `X-Real-IP` / `X-Forwarded-For` 并传入 Service |
| `application.yml` | 新增 `g01.sms.ip-limit-per-minute`；移除阿里云 AK/SK 默认值；Redis 地址改环境变量 |
| `application-dev.yml` | 移除明文 DB 密码默认值；短信 provider 默认回落到 `log`，避免无凭据时启动失败 |

> **为什么不用「改密时间戳 + iat」**：JWT 的 `iat` 精度是秒，改密与登录发生在同一秒时，
> 旧 token 与新 token 无法区分。token 版本号没有这个窗口，且只需一个 Redis 整数键。

**验证（`scripts/verify-password-reset.mjs`，28/28 通过，真实 HTTP + 真实 Redis）**

| 场景 | 结果 |
|---|---|
| 正确验证码重置 | 200；旧密码登录 40100；新密码登录 200 |
| 旧 token 访问 `/auth/me` | `40100 密码已重置，请重新登录` |
| 连续 5 次错误 | 提示从「还可尝试 4 次」递减到 0；第 6 次即使输对也提示「次数过多」 |
| 重新获取验证码 | 失败计数清零，再错从 4 次重新计数 |
| 20 个并发错误请求 | 失败计数封顶 5，全部 40001，未突破上限 |
| 人为写入无 TTL 的失败键 | 下一次 INCR 后 TTL 恢复为 300 秒 |
| 同一 IP 第 6 次发码 | `40001 请求过于频繁，请稍后再试`；换 IP 立即可用 |
| 回归 | 接口冒烟 42/42、忘记密码 E2E 11/11、控制台无 JS 异常 |

> 测试过程中创建的测试账号与活动已清理；`student01` 密码已恢复为 `123456`。
> 同时修正了清理脚本的一个隐患：删除已结项测试活动后 `club.budget_used` 不会自动回退，
> `scripts/cleanup-test-data.sh` 现在会按「已结项实际支出 + 在途批准额」重算预算。

### 7.11 发码顺序、失败补偿与 Lua 脚本治理（v1.5.2）

**问题**：原实现「先发短信、成功后再写 Redis」，在以下场景会留下不一致：

| 场景 | 后果 |
|---|---|
| 短信通道慢、异步回调，或 `send()` 只是提交任务 | 用户可能已收到短信，但 Redis 里还没有验证码，输入后提示「验证码已过期」 |
| 发送超时抛异常，但短信实际已下发 | 缓存没写，用户拿着真实收到的码无法重置 |
| 通道内部 catch 掉异常后返回 `null`/空串 | 上层静默回退到本地 code，短信没发出去却提示「验证码已发送」 |
| 两个并发请求同时通过 60 秒节流检查 | 同一用户收到两条短信 |

**处理（先缓存、后发送、失败补偿）**

```text
checkIpLimit
  → 校验用户名 + 手机号
  → setIfAbsent(limitKey, 60s)        抢占冷却窗口（并发只能成功一个）
  → SET codeKey = code (TTL 300s)     先落缓存
  → smsSender.send(...)               再发短信
       ├─ 返回 null/空白 → 视为失败
       ├─ 返回不同验证码 → 覆盖 codeKey（保证“短信里的码 = 缓存里的码”）
       └─ 成功 → 清 failKey、保留 limitKey
  → 任意异常（BusinessException / 其他）
       → 删除 codeKey + limitKey
       → 原样抛出（不再把 50000 系统错误包装成 40001 参数错误）
```

| 改动 | 说明 |
|---|---|
| 顺序 | 先写缓存再发送；用户收到短信时缓存里一定已有可校验的码 |
| 失败补偿 | 发送失败立即删除验证码与冷却键，用户可马上重试，不会被白锁 60 秒 |
| 空返回值 | `SmsSender.send()` 返回 `null`/空白一律视为通道未确认下发，抛 `50000`，不再静默回退 |
| 冷却窗口 | 由 `setIfAbsent` 原子抢占，解决并发重复发送；失败时释放 |
| 异常语义 | `BusinessException` 原样抛出（保留云厂商的可执行提示），其他异常统一 `50000` |
| 异步通道 | 现有 log/http/aliyun-pnvs 三个实现都是同步返回；若未来接入“提交任务”型通道，需要它提供失败回调，否则服务端无法回收已写缓存 |

**Lua 脚本下沉到资源文件**

| 文件 | 用途 |
|---|---|
| `backend/src/main/resources/lua/incr_with_ttl.lua` | INCR 并保证 TTL，首次或 TTL 丢失时补 `EXPIRE` |
| `backend/src/main/resources/lua/verify_sms_code.lua` | 校验验证码 + 原子累计失败次数，返回 `-2/-1/0/>0` |
| `backend/src/main/java/com/g01/club/config/RedisScripts.java` | 启动时从 classpath 加载并缓存脚本，供验证码与 token 版本号复用 |

> 相比 Java 字符串常量：Lua 有独立文件、diff 清晰、不需要转义引号、可被单元测试直接加载；
> 加载失败会在启动阶段暴露，而不是第一次发短信才报错。

**测试（真实执行）**

| 测试 | 结果 |
|---|---|
| `mvn test`：`RedisScriptsTest` | 2/2，断言脚本路径、关键命令与返回分支 |
| `mvn test`：`PasswordResetServiceImplTest` | 4/4：空返回清理、异常保留错误码、不同码覆盖缓存、并发抢占冷却 |
| 失败路径（`SMS_PROVIDER=http` + 不可达网关） | 两次请求均 `50000 短信发送失败`；Redis 的 code/limit 均为 `nil`；第二次未被 60 秒节流 |
| 回归 `verify-password-reset.mjs` | 28/28 |
| 后端构建 | `BUILD SUCCESS`（125 个 Java 源文件） |

**设计取舍**

| 方案 | 优点 | 代价 |
|---|---|---|
| 先写缓存、后发送（当前） | 收到短信必有码；发送失败可补偿 | 需要补偿逻辑；异步通道失败可能留下最长 300s 的无效码 |
| 先发送、后写缓存（原实现） | 不会留下无效码 | 慢/异步通道会出现「有短信、无缓存」，用户无法重置 |
| Lua 放 Java 常量 | 少一次文件读取 | 难读、难测、易写错引号；多处复制后容易分叉 |
| Lua 放 resources（当前） | 可读、可测、可复用；启动即校验 | 多两个资源文件，需保证打包进 jar |

### 7.12 结项票据上传与在线预览（v1.6）

**背景**：原结项表单的「票据附件」是一个逗号分隔的地址输入框，学生必须先把图片传到别处再粘贴 URL；
审核页只显示一串链接，无法直接核对票据，也没有下载入口。

**交互设计**

| 角色 | 页面 | 行为 |
|---|---|---|
| 学生 | 活动详情 → 结束并提交结项 | 点击「上传票据」可多选图片/PDF；上传成功显示缩略图、原始文件名、大小；可移除；提交时把 `/api/files/{id}` 逗号拼接写入 `attachment_urls` |
| 学生 | 活动详情 → 结项单 | 缩略图网格；点击图片放大；PDF 弹窗内嵌预览；「下载」使用原始文件名 |
| 管理员 | 结项审批 → 查看 | 抽屉直接显示缩略图（不再需要先打开链接）；点击预览、下载与详情页一致 |
| 学生 | 结项被驳回后重提 | 自动回填上次的实际支出、票据张数、总结与附件，可增删后重新提交 |

**后端接口（5 个，均需登录）**

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/files/upload` | `multipart/form-data`，字段名 `file`；返回 `{id,name,url,previewUrl,downloadUrl,contentType,size,image}` |
| GET | `/api/files/{id}/meta` | 元数据（原始文件名/大小/类型），前端先取它再决定是否加载图片 |
| GET | `/api/files/{id}` | `inline` 预览，图片/PDF 流式返回 |
| GET | `/api/files/{id}/download` | `attachment` 下载，`Content-Disposition` 带 UTF-8 原始文件名 |
| DELETE | `/api/files/{id}` | 上传人/管理员删除；未被结项单引用时真正删除对象，已引用返回 `false`（只从表单移除） |

**存储设计（MinIO，不新增数据库表）**

文件与元数据都存 MinIO bucket（默认 `g01-receipts`），**不再写服务器本地目录**：

```text
bucket: g01-receipts
├── receipts/{32位随机id}.png     实际文件
└── receipts/{32位随机id}.json    元数据 {name, contentType, size, uploaderId, uploadedAt}
```

| 配置 | 说明 |
|---|---|
| `MINIO_ENDPOINT` | MinIO 地址，支持 http/https；compose 内为 `http://g01-minio:9000` |
| `MINIO_ACCESS_KEY` / `MINIO_SECRET_KEY` | 凭据，生产通过环境变量注入 |
| `MINIO_BUCKET` | bucket 名，启动时 `bucketExists` 检查并按需 `makeBucket` |
| `UPLOAD_MAX_SIZE` | 单文件字节上限，默认 20MB |

`settlement.attachment_urls` 继续保存逗号分隔的 `/api/files/{id}`，与原有外链格式兼容；
读取时按逗号拆分，前端 `AttachmentList` 同时支持站内文件与历史外链。

**移除即清理（避免 MinIO 孤儿对象）**

- 前端在结项表单点「移除」时调用 `DELETE /api/files/{id}`，随后才从表单列表删除。
- 后端先查 `settlement.attachment_urls`：未被任何结项单引用 → 删除 MinIO 的文件对象与 `.json` 元数据；
  已被引用 → 返回 `data=false`，不删除，保护历史结项单的票据。
- 只有上传人本人或管理员可以删除；审核员只能看不能删。
- 结项被驳回后重提：提交成功后（`afterCommit`）对比新旧 `attachment_urls`，
  清理被替换掉的旧票据；仍被其他单据引用的会自动跳过。
- 删除失败不影响表单提交，前端静默忽略；遗留对象可通过后台清理任务处理。

| 决策 | 原因 |
|---|---|
| 对象键用随机 id，不用原始文件名 | 避免中文/空格/路径穿越/重名覆盖；原始文件名只用于展示与下载头 |
| 每个文件配一个 `.json` 元数据对象 | 不新增表即可保存原始文件名、大小、上传人；MinIO 重启后仍可读 |
| 抽出 `ObjectStorage` 接口，MinIO 为唯一实现 | 业务层不依赖 SDK；单元测试用内存实现，不必启动 MinIO |
| 启动时等待 MinIO 并自动建 bucket | compose 同时启动时 MinIO 可能晚就绪，最多重试 15 次 × 2 秒 |
| 对象不存在映射 40400、网络/鉴权映射 50000 | 前端能区分“文件没了”和“存储故障” |
| 只接受 JPG/PNG/GIF/WebP/PDF | 票据场景够用，排除 SVG/HTML 等可执行内容 |
| 扩展名 + 文件头双重校验 | 防止把 HTML 改名为 `.png` 上传；校验失败返回 40001 |
| 读取按「上传人 / 审核员 / 管理员」鉴权 | 学生不能读他人票据；审核员需要看本社团学生票据 |

**一次性 multipart 流的处理**

`MultipartFile.getInputStream()` 在部分容器/实现下只能读取一次。魔数校验如果先打开流、读完再关闭，
后面写入 MinIO 时再次 `getInputStream()` 可能拿到空流，表现为「上传成功但文件 0 字节」。

现在的实现只打开一次流：

```java
InputStream in = file.getInputStream();
int n = in.readNBytes(head, 0, 12);          // 读文件头
// 校验通过后，把已读的 12 字节 + 剩余流拼回完整内容
storage.put(key, new SequenceInputStream(new ByteArrayInputStream(head, 0, n), in), size, type);
```

`FileServiceImplTest` 里用只允许读一次的 `OneShotMultipartFile` 复现该场景，断言上传后读回的字节
与原文件完全一致；真实 MinIO 集成测试也验证了 69 字节 PNG 上传/下载字节一致。

**前端为什么用 Blob 而不是 `<img src>`**

`/api/files/{id}` 需要 JWT，而 `<img src>` 无法携带 `Authorization` 头。因此前端统一用 Axios
`responseType: 'blob'` 拉取，再 `URL.createObjectURL` 给 `<img>` / `<iframe>` / 下载链接使用；
对象在组件卸载时 `revokeObjectURL`，避免内存泄漏。这样既不把 Token 放进 URL，也不需要文件接口匿名开放。

**部署注意**

| 环境 | 做法 |
|---|---|
| 本地开发 | 启动本机 MinIO（如 `minio server D:\Minio\data`），后端连 `http://127.0.0.1:9000` |
| Docker Compose | `minio` 作为可选 profile（默认由宿主机 MinIO 提供服务）+ 具名卷 `minio-data`；backend 通过 `http://g01-minio:9000` 访问，容器化时不向宿主机暴露端口 |
| Kubernetes | 已提供 `k8s/09-minio.yaml`（Deployment + PVC + Service）；backend 通过 `http://g01-minio:9000` 访问，也可换成外部 MinIO/S3 |

**验证（真实执行）**

| 测试 | 结果 |
|---|---|
| `mvn test`：`FileServiceImplTest` | 12/12：上传读取、PDF、伪造文件头、非法扩展名、路径穿越、学生越权、审核员/管理员可读、非法 id、一次性流、删除（未引用/已引用/越权） |
| `node scripts/file-upload-test.mjs` | 20/20：针对真实本地 MinIO 上传、字节一致、附件下载头、未登录 40100、跨学生 40300、未引用删除、已引用禁止删除 |
| `node scripts/ui-receipt-test.mjs` | 11/11：上传→移除（删除 MinIO 对象）→重新上传→提交；管理员审批抽屉预览→放大→下载 |
| 结项驳回重提（真实 API） | 旧票据 `meta` 变 `40400`，新票据 `200`，旧对象在 `afterCommit` 被清理 |
| 截图 | `docs/screenshots/25-receipt-upload.png`、`26-receipt-approval.png`、`27-receipt-preview.png` |
| 回归 | 后端 18 项单测、接口冒烟 42/42、密码重置 28/28 |

**已知限制**

- 上传后未提交结项的文件会成为 MinIO 中的孤儿对象；当前靠人工清理，后续可加定时任务按 `uploadedAt` 清理。
- 审核员可读取任意上传人票据（文件本身不携带社团信息）；如需严格按社团隔离，应在元数据中记录 activityId/clubId 并在读取时校验。
- PDF 预览依赖浏览器内置 PDF 阅读器；不支持时仍可下载。