# 成员分工表

> 本表为 G01 小组定稿版：姓名、角色与模块归属已确定，工作量按仓库主责文件实际统计。
> 仓库采用集中提交（4 次 commit），个人提交数如需按 commit 统计，可执行
> `git log --author="<姓名>" --oneline | wc -l`；本表以文件归属与代码行数为工作量口径。

## 1. 基本信息

| 角色 | 姓名 | 主要负责 | 主责文件数 | 主责代码行数 |
|---|---|---|---|---|
| 组长 | 陈俊哲 | 后端状态机与经费事务、JWT 鉴权、K8s 部署、发布回滚与 HPA | 28 | 3,790 |
| 组员 | 包博文 | 前端页面与组件、统计看板、Compose / Nginx 编排、前端 E2E | 58 | 6,222 |
| 组员 | 余海翔 | 数据库与种子数据、审批三页、账号安全与票据存储、故障演练与文档 | 48 | 6,752 |

> 三人均覆盖：①前端页面；②后端接口；③部署 / 运维工作。合计主责 134 个文件、16,764 行，
> 另有 entity / dto / vo 等公共骨架约 2,040 行由三人共同维护。

## 2. 模块与文件归属

### 2.1 陈俊哲 —— 后端核心 + K8s + 发布回滚

| 类别 | 文件 | 说明 |
|---|---|---|
| 前端 | `frontend/src/views/activity/detail.vue` | 活动详情：流程步骤条、经费明细、审批时间线 |
| 后端 | `backend/src/main/java/com/g01/club/service/impl/ActivityServiceImpl.java` | 10 状态状态机、乐观锁、事务 |
| 后端 | `backend/src/main/java/com/g01/club/service/impl/SettlementServiceImpl.java` | 结项审批、预算回写 |
| 后端 | `backend/src/main/java/com/g01/club/mapper/ClubMapper.java` | 预算原子条件更新 |
| 后端 | `backend/src/main/resources/mapper/ActivityMapper.xml` | 多条件分页 + CAS 更新 |
| 后端 | `backend/src/main/java/com/g01/club/security/*` | JWT、拦截器、`@RequireRole` |
| 部署 | `k8s/00～10*.yaml`（10 个可 apply 清单） | Namespace/ConfigMap/Secret/PV/PVC/四套 Deployment+Service/Ingress/HPA |
| 部署 | `backend/Dockerfile`、`frontend/Dockerfile` | 两份多阶段镜像 |
| 部署 | `docs/runbook.md` §4、§5 | 发布、回滚、扩缩容操作 |
| 脚本 | `scripts/check-k8s.mjs`、`scripts/gen-k8s-configmap.mjs` | 清单 32 项校验与生成 |

### 2.2 包博文 —— 前端页面 + 统计 + Compose

| 类别 | 文件 | 说明 |
|---|---|---|
| 前端 | `frontend/src/views/activity/list.vue`、`form.vue`、`dashboard/`、`club/`、`user/`、`profile/`、`settlement/`、`error/` | 10 个路由页面 |
| 前端 | `frontend/src/views/statistics/index.vue` | 统计看板（7 项指标） |
| 前端 | `frontend/src/components/*.vue`（10 个） | PageTable/SearchBar/StatusTag/StatCard/StatePanel/PageHeader/三种图表/表单体/表单弹窗 |
| 前端 | `frontend/src/utils/request.js`、`router/guard.js` | Axios 统一封装、路由守卫 |
| 前端 | `frontend/src/stores/*.js`（3 个） | user / app / dict |
| 后端 | `backend/src/main/java/com/g01/club/controller/StatisticsController.java`、`service/impl/StatisticsServiceImpl.java` | 统计接口与 7 项指标聚合 |
| 部署 | `compose.yaml`、`.env.example`、`frontend/nginx.conf` | 四服务编排、反代配置 |
| 脚本 | `scripts/ui-smoke-test.mjs`、`scripts/ui-receipt-test.mjs`、`scripts/serve-dist.mjs` | 前端端到端验证 |

### 2.3 余海翔 —— 数据库 + 审批流程 + 账号安全 + 故障演练

| 类别 | 文件 | 说明 |
|---|---|---|
| 数据库 | `database/schema.sql`、`database/seed.sql` | 8 表、约 20 个索引、23 条活动种子数据 |
| 后端 | `backend/src/main/java/com/g01/club/controller/ActivityController.java`、`SettlementController.java`、`AuthController.java`、`UserController.java`、`ClubController.java`、`DictController.java`、`FileController.java`、`HealthController.java` | 30 个接口 |
| 后端 | `service/impl/ActivitySupport.java`、`OperationLogServiceImpl.java` | 校验支撑、状态日志 |
| 后端 | `service/impl/PasswordResetServiceImpl.java`、`UserRegistrar.java` | 注册防重、验证码找回密码、token 版本失效 |
| 后端 | `service/impl/FileServiceImpl.java`、`service/storage/*` | 票据校验与 MinIO 存储 |
| 前端 | `frontend/src/views/approval/review.vue`、`fund.vue`、`settlement.vue`；`login/`、`register/`、`forgot/` | 三个审批页 + 三个账号页 |
| 部署 | `k8s/01-configmap.yaml`（initdb 脚本）、`docs/incident-record.md` | 数据库初始化与 F1 演练 |
| 脚本 | `scripts/api-smoke-test.mjs`、`scripts/ui-register-test.mjs`、`scripts/ui-role-register-test.mjs`、`scripts/ui-forgot-test.mjs`、`scripts/verify-password-reset.mjs`、`scripts/file-upload-test.mjs` | 接口冒烟与账号/票据专项 |
| 文档 | `docs/requirements.md`、`database-design.md`、`business-flow-record.md`、`incident-record.md` | 需求/数据库/流程/事故 |

## 3. 工作量参考（由仓库实际统计）

| 项 | 数量 |
|---|---|
| 后端 Java 文件 / 接口操作数 | 125 个 / 52 个 |
| 前端 `.vue` / `.js` 文件 | 36 个 / 20 个 |
| 数据库表 / 索引 | 8 张 / 约 20 个索引 |
| K8s 清单文件 / 资源对象 | 10 个 / 17 个 |
| 自动化测试 | 单元 18、接口 42、前端 E2E 73、密码重置安全 28、清单 32 |
| 代码与配置行数 | 约 1.88 万行（不含文档与构建产物） |

## 4. 协作机制

1. 接口契约先行：以 `docs/requirements.md` 的接口清单与状态表为准，前端按契约对接。
2. 分支与提交：`main` 始终可构建；提交信息格式 `<模块>: <动作>`，单次提交只做一件可独立验证的改动。
3. 每日联调：`api-smoke-test.mjs` + `ui-smoke-test.mjs` 回归，任一脚本红灯不合并。
4. 交叉评审：状态机、权限、事务三处改动必须由另一名成员复核；SQL 变更同步 `database-design.md`。
5. 文档与证据同步：命令输出落到 `docs/` 与 `evidence/`，报告数据全部来自真实运行结果。

## 5. 答辩分工

| 环节 | 主讲 | 时长 | 内容 |
|---|---|---|---|
| 开场与选题 | 陈俊哲 | 2 分钟 | 痛点、目标与规模基线 |
| 架构与后端核心 | 陈俊哲 | 4 分钟 | 分层架构、状态机、经费事务与并发控制 |
| 前端与统计演示 | 包博文 | 4 分钟 | MVVM、路由守卫、看板指标与现场演示 |
| 数据与安全保障 | 余海翔 | 3 分钟 | ER 与索引、账号安全链路、票据存储 |
| 故障演练与测试 | 余海翔 | 2 分钟 | F1 故障链、测试矩阵与缺陷修复 |
| 总结与问答 | 全员 | 3 分钟 | 亮点、不足与改进方向 |
