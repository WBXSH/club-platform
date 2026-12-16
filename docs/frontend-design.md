# 前端设计（MVVM）

## 1. 分层结构

```
views（页面，负责取数与交互编排）
  ├── components（纯展示/交互组件，不发请求）
  ├── stores（Pinia：user / app / dict）
  ├── api（每模块一组函数，只返回 Promise）
  └── utils（request 统一封装、格式化、校验、常量）
```

- **Model**：`api/*` + `stores/*`（数据来源与状态）
- **ViewModel**：`views/*` 中的 `<script setup>`（computed / watch / 事件处理）
- **View**：`<template>`（Element Plus 组件 + `v-if` 按状态渲染）

## 2. 组件划分

```mermaid
graph TD
  Layout[index.vue] --> Sidebar
  Layout --> Navbar --> Breadcrumb
  Dashboard --> StatCard
  Dashboard --> PageTable
  Dashboard --> BarChart
  List[activity/list.vue] --> SearchBar
  List --> PageTable
  List --> StatusTag
  Detail[activity/detail.vue] --> PageHeader
  Detail --> StatusTag
  Detail --> ApprovalDialog
  Form[activity/form.vue] --> ActivityFormFields
  Review[approval/review.vue] --> ApprovalDialog
  Fund[approval/fund.vue] --> ApprovalDialog
  Settlement[approval/settlement.vue] --> ApprovalDialog
  Statistics --> StatCard
  Statistics --> RingChart
  Statistics --> BarChart
  Statistics --> LineChart
  PageTable --> StatePanel
```

### 可复用组件清单（14 个）

| 组件 | props | emits | 插槽 | 复用位置 |
|---|---|---|---|---|
| `PageTable` | `columns, data, loading, error, total, pageNum, pageSize, selection, rowKey` | `page-change, size-change, retry, selection-change` | `toolbar`、**`column-<prop>`（具名作用域插槽）** | 活动/结项/社团/用户/审批/工作台列表 |
| `SearchBar` | `modelValue, fields, loading` | `update:modelValue, search, reset` | `extra` | 全部列表页 |
| `StatusTag` | `status, namespace('activity'\|'settlement'\|'role'), effect` | — | — | 全站状态列与详情 |
| `StatCard` | `title, value, unit, trend, icon, color` | `click` | `default`、`footer` | 工作台、统计页、个人中心 |
| `ActivityFormDialog` | `visible, mode, model, categories, fundSubjects, submitting` | `update:visible, submit` | `footer` | 列表页快速发起 |
| `ActivityFormFields` | `modelValue, categories, fundSubjects, disabled` | `update:modelValue` | `default` | **新增与编辑复用同一表单体** |
| `ApprovalDialog` | `visible, action, title, needAmount, maxAmount, tips, submitting` | `update:visible, submit` | — | 审核 / 经费 / 结项三处 |
| `PageHeader` | `title, subtitle, back` | `back` | `actions` | 各页顶部 |
| `StatePanel` | `type('empty'\|'error'), description` | `retry` | `icon`、`default` | 列表错误态、详情异常 |
| `RingChart` | `data, size, thickness, centerValue, centerLabel, showLegend` | — | — | 统计页状态分布 |
| `BarChart` | `data, horizontal, color, formatter` | — | — | 社团排名、工作台状态柱状图 |
| `LineChart` | `data, height, color, formatter` | — | — | 统计页月度趋势 |
| `AttachmentList` | `files, removable, emptyText` | `remove` | — | 活动详情的结项单、结项审批抽屉 |
| `FileUploader` | `modelValue, max` | `update:modelValue` | — | 结束并提交结项弹窗 |

组件规范：单文件 ≤ 250 行；`<script setup>` + `defineProps/defineEmits`；**业务组件不发起接口请求**，
数据由父页面传入，事件向上抛出。唯一例外是 `AttachmentList`：票据接口需要 JWT，无法用 `<img src>`，
因此它内部用 Axios `responseType: 'blob'` 拉取图片并转 objectURL，用于缩略图、预览与下载。

图表组件为手写 SVG/CSS，不引入 ECharts，减小产物体积且避免运行期额外依赖。

## 3. Pinia Store（3 个）

| store | state | getters | actions | 持久化 |
|---|---|---|---|---|
| `user` | `token, userInfo` | `isLogin, role, roles, displayName, clubName, isStudent/isReviewer/isAdmin` | `login, fetchMe, updateProfile, changePassword, logout, reset` | `localStorage`：`g01_token`、`g01_user`，启动时恢复 |
| `app` | `sidebarCollapsed, pageLoading, breadcrumbs` | `layoutClass` | `toggleSidebar, setBreadcrumbs, setPageLoading` | `localStorage`：`g01_sidebar_collapsed` |
| `dict` | `categories, reasons, fundSubjects, statusMap, loaded` | `categoryLabel, statusLabel, statusColor, reasonLabel, fundSubjectLabel` | `loadDicts(force), reset` | `sessionStorage`：`g01_dict_cache` |

**退出登录**：`user.logout()` 清空 token / userInfo / localStorage，并调用 `dict.reset()` 清空字典缓存，
防止换角色后残留上一角色的字典数据。

## 3.1 注册页（`views/register/index.vue`）

- 路由 `/register`，`meta.public = true`，已登录访问由守卫重定向到工作台
- 字段与后端 `RegisterDTO` 逐条对齐：用户名（4-50，`^[A-Za-z0-9_]+$`）、密码（6-32）、确认密码、
  姓名、学号、所属社团（下拉）、手机号与邮箱（选填）
- 社团下拉在**未登录**状态下请求 `GET /api/clubs/options`（后端已加入拦截器白名单）
- 提交成功后直接调用 `userStore.login()` 自动登录并进入工作台；自动登录失败则回落到
  `/login?username=xxx` 并预填用户名
- 密码只在内存中短暂存在，不写 localStorage；注册不返回 token，token 由随后的登录接口下发

## 4. 路由守卫

`router/guard.js` 的 `beforeEach`：

1. `meta.public` 直接放行；已登录访问 `/login` 重定向 `/dashboard`
2. 无 token → `{ path: '/login', query: { redirect: to.fullPath } }`
3. 有 token 但 store 无 userInfo → `await userStore.fetchMe()`，失败则清 token 回登录
4. `to.meta.roles` 不含当前角色 → `/403?from=...`
5. 字典未加载则 `loadDicts()`（失败不阻断页面）
6. `afterEach` 设置 `document.title = meta.title + ' · 社团活动平台'`

登录成功后 `router.replace(route.query.redirect || '/dashboard')`，实现"回到原页面"。

> ⚠️ **前端守卫与按钮级 `v-if` 只用于体验优化，不能替代后端权限校验。**
> 真正的权限判定在 `JwtInterceptor`（接口级角色）+ Service（数据范围：本人 / 所指导社团 / 全平台）。
> 修改 URL 或直接调用接口时，后端一律返回 `40300`。

## 5. Axios 约定

```js
// utils/request.js
baseURL: '/api'      // 相对路径：dev 走 Vite proxy，prod 走 Nginx 反代，同一份产物跨环境可用
timeout: 15000
请求拦截：注入 Authorization: Bearer <token>
响应拦截：code===200 → 直接返回 data（统一解包）
         40100 → 清 token + 跳 /login?redirect=... 
         40300 → "无权限访问"
         50000 → "服务器异常，请稍后重试"
         其他业务码 → ElMessage.error(message) + reject
         超时/网络错误 → 区分提示
```

- 每个 `api/*.js` 只导出函数，不写 try/catch
- 页面请求统一 `try / catch / finally`，`finally` 里复位 loading，配合 `:loading` 防重复提交

## 6. 交互规范

- 表单：`el-form` + `rules`，失焦与提交双校验；金额用 `el-input-number`（精度 2，最小 0.01）
- 明细合计 ≠ 申请金额时禁止提交并高亮（`ActivityFormFields` 的 `sum-hint`）
- 危险操作（取消、驳回、删除）一律 `ElMessageBox.confirm` / `prompt` 二次确认，驳回必填原因
- 状态色：待审=蓝、驳回=红、已批准=青、执行中=橙、已结项=绿、已取消=灰（`StatusTag` 统一映射）
- 金额千分位 `formatMoney`，空值显示 `--`
- 1366×768 下无横向滚动（`.el-main { overflow-x: hidden }`）

## 7. 列表三态与防重

| 状态 | 实现 |
|---|---|
| 加载中 | `PageTable` 的 `v-loading`；统计页用 `el-skeleton` |
| 空数据 | `el-empty` + 引导按钮 |
| 错误 | `StatePanel type="error"` + 重新加载（调用同一查询方法） |
| 防重复提交 | 所有提交按钮 `:loading="submitting"` + `:disabled`，`finally` 复位 |
