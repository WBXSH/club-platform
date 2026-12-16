# AI 使用说明

## 1. 使用了什么工具

| 工具 | 用途 |
|---|---|
| DeepSeek Harness（AI 编码助手，模型 deepseek-flash） | 需求解析、代码生成、脚本编写、文档起草、测试执行与问题定位 |
| MySQL 8.0.37（本地隔离实例，端口 3307） | 建库、灌数据、跑一致性断言 |
| Maven 3.9.1 + JDK 22（`--release 21`） | 后端构建与运行验证 |
| Node.js 20 + npm 11 | 前端构建、接口冒烟脚本 |
| Playwright-Core + 本机 Edge（无头） | 前端端到端验证与截图 |
| Docker CLI / kubectl | 2026-12-15 在本机 Docker Desktop 28.3.3 + minikube v1.39.0 上实际部署、发布、HPA 与故障演练取证 |

## 2. 覆盖了哪些环节

| 环节 | AI 参与程度 | 说明 |
|---|---|---|
| 需求解析 | 高 | 把任务书 §1~§11 拆成 P0~P11 阶段与验收清单 |
| 数据库设计 | 高 | 生成 schema.sql / seed.sql，并写 SQL 断言自检 |
| 后端实现 | 高 | 分层骨架、状态机、乐观锁、事务、统计 SQL、异常体系 |
| 前端实现 | 高 | 路由/守卫/store/组件/页面/图表组件 |
| 容器与 K8s 清单 | 高 | 两份 Dockerfile、compose、11 个清单（含 Redis、MinIO）、HPA |
| 测试执行 | 中 | AI 编写并执行脚本；结论来自真实返回，不是推断 |
| 文档 | 高 | 起草全部 docs；事实性数据来自实际执行输出 |
| 答辩材料 | 高 | Docker 专用 16 页 PPT 与约 5 分 36 秒的中文旁白视频由 AI 基于真实证据生成；口播稿见 `docs/docker-video-script.md`，答辩前须由组员复核 |
| 部署实操 | 中 | 2026-12-15 由 AI 助手协助在本机执行 Docker/Compose/minikube 实际部署与取证；原始输出保存在 `evidence/`，组员答辩前需能复核与解释 |

## 3. 如何人工核验与修正

AI 产出**不是直接采信**，而是通过以下手段逐条验证：

### 3.1 构建即验证

- `mvn -DskipTests package`：98 个 Java 文件全部通过编译（编译器是最终裁判）
- `npm run build`：Vite 打包 1738 个模块，任何 import/模板语法错误都会中断构建

### 3.2 数据一致性断言（SQL）

种子数据写入后执行 11 项断言，全部为 0 违规：

```sql
-- 明细合计 = 申请金额
SELECT COUNT(*) FROM (SELECT a.id FROM activity a JOIN activity_item i ON i.activity_id=a.id
  GROUP BY a.id,a.apply_amount HAVING SUM(i.amount)<>a.apply_amount) t;   -- 0
-- 预算占用 = 单据聚合
SELECT c.name,c.budget_used,IFNULL(x.used,0) FROM club c LEFT JOIN (...) x ON x.club_id=c.id;  -- 6/6 一致
```

### 3.3 接口冒烟（真实 HTTP）

`scripts/api-smoke-test.mjs` 跑 42 项断言，**首轮 36/42 通过**，AI 据此定位并修复了 2 个真实缺陷：

| 缺陷 | 现象 | 根因 | 修复 |
|---|---|---|---|
| 结项审批不认 `PASS` | `/settlements/{id}/audit` 传 `PASS` 返回 40001 | `ActionEnum` 只有 APPROVE/REJECT | 增加 `parseAuditAction()` 兼容 `PASS/REJECT` |
| 通过率恒为 100% | 管理员统计「申请通过率」总是 100% | 预设时间范围把「开始时间在未来」的活动排除，导致驳回样本被过滤 | 预设范围只限制下界（本年 1 月 1 日至今） |

另外 2 项失败是**测试脚本自身错误**（用了 5 位密码触发 `@Size(min=6)`；用 `FUND_REJECTED` 状态的活动测「待经费审批」），
修正脚本后复跑 42/42。这说明断言跑在真实行为上，而不是"期望即正确"。

### 3.4 前端端到端（真实浏览器）

`scripts/ui-smoke-test.mjs` 用无头 Edge 跑 24 项断言，首轮暴露 1 个真实问题（截图抓到的是上一页）：

- 现象：点击菜单后立即截图，因 `transition` 0.18s 未结束，截到工作台
- 结论：**不是应用缺陷，是测试时序问题**
- 修复：加入"等待页面特征选择器 + 400ms 动画窗口"，复跑 24/24、控制台零错误

### 3.5 清单断言（K8s）

2026-12-15 已在真实 minikube 集群上完成 `kubectl apply --dry-run=client -f k8s/`（19 个对象，退出码 0）和实际部署；同时保留 `scripts/check-k8s.mjs` 的 32 项交叉断言作为辅助校验（32/32 通过）。早期 2026-11-06 本机无集群时的历史记录保存在 `evidence/03-k8s-deploy/archive/`，未删除。

### 3.6 故障演练

2026-12-15 在真实 minikube 集群中完成 F1（INC-G01-001）：正式注入采用允许的“启动命令错误”，把 Backend 容器的 command 覆盖为不存在的 jar，真实观察到 `CrashLoopBackOff`、Last State Exit Code 1、BackOff 事件和容器日志；修复后 `/api/health` 200、登录 200。`DB_HOST` 错误作为补充对照归档在 `evidence/07-incident/archive/`，未冒充主故障现场。所有截图与命令输出来自真实执行，未伪造。

## 4. 人工决策点（AI 提出、由人确认）

| 决策 | 备选 | 最终选择 | 原因 |
|---|---|---|---|
| JDK 版本 | 装 JDK 21 / 用 JDK 22 | 用 JDK 22 + `release 21` | 本机无 JDK 21；字节码仍是 21，依赖与语法不受影响 |
| 数据库测试方式 | 用本机 3306 / 起隔离实例 | 起临时实例（3307） | 不干扰本机已有 MySQL 数据 |
| 图表实现 | ECharts / 手写 SVG | 手写 SVG | 少一个运行时依赖，产物更小 |
| 学生数据范围 | 本人 / 本人+本社团 | 仅本人 | 任务书 §2.2 硬性规则「访问他人单据一律 40300」优先 |
| 前端表单组件 | 页面与弹窗各写一份 / 抽出表单体 | 抽出 `ActivityFormFields` | 消除重复，满足"新增与编辑复用同一表单" |

> 上述差异均记录在 `docs/requirements.md` §6「与原始需求书的差异说明」。

## 5. 未使用 AI 的部分

- 演示账号密码、库名、镜像 tag、命名空间等**常量**：来自任务书，非 AI 编造
- 所有**执行输出**（构建日志、接口返回、SQL 结果、截图）：来自真实命令
- 组员姓名、学号、Git 提交数：需组员自行填写（`docs/contribution-table.md` 已注明）

## 6. 结论

AI 承担了约 80% 的编码与文档起草工作量，但**每一条结论都由构建、断言或浏览器行为验证**。
过程中产生的 3 个真实缺陷（结项动作枚举、统计时间范围、测试时序）均是在验证阶段发现并修复的，
而非"一次生成即通过"——这部分修正过程本身也是交付质量的一部分。
