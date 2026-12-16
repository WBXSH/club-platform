# G01 社团活动与经费申请平台

面向高校社团，把「活动申请 → 审核 → 经费审批 → 活动执行 → 结项报销」全流程线上化，
并提供经费使用率、预算占用率、通过率、月度趋势等统计。
结项时可直接上传票据图片/PDF，审核页缩略图预览、点击放大并按原文件名下载。

- 后端：Java 21（JDK 22 编译、`--release 21` 字节码）+ Spring Boot 3.3.3 + MyBatis-Plus 3.5.7 + MySQL 8.0 + Redis（Redisson 布隆过滤器/分布式锁）+ MinIO（票据对象存储）
- 前端：Vue 3 + Vite 5 + Element Plus + Pinia + Vue Router + Axios（纯静态产物，接口一律相对路径 `/api`）
- 部署：Docker 多阶段镜像 + Compose（frontend/backend/mysql 核心三服务 + 后端运行依赖 Redis）+ Kubernetes（minikube/kind/k3s）+ HPA

```
G01-project/
├── backend/        Spring Boot 后端（52 个接口，10 状态状态机）
├── frontend/       Vue3 前端（16 个路由页面，14 个可复用组件，3 个 Pinia store）
├── database/       schema.sql + seed.sql（空库顺序执行即可）
├── k8s/            11 个清单文件 / 19 个对象（含 Redis、MinIO）
├── scripts/        压测、端到端测试、清单校验、清单生成等脚本
├── docs/           设计文档、操作记录、事故记录、接口导出与测试证据
├── evidence/       七组运行证据
├── compose.yaml    核心三服务 + 运行依赖 Redis + 自定义网络 + 具名卷 + healthcheck
├── .env.example    环境变量模板
└── README.md
```

---

## 1. 演示账号

| 账号 | 密码 | 角色 | 说明 |
|---|---|---|---|
| `student01` ~ `student06` | `123456` | 学生 | 发起申请、提交结项、查看本人单据 |
| `teacher01` ~ `teacher03` | `123456` | 审核员 | 审核所指导社团的活动 |
| `admin01` ~ `admin03` | `123456` | 管理员 | 经费审批、结项审批、社团/用户管理、全平台统计 |

> 密码在库中为 BCrypt 密文，由 `BCryptPasswordEncoder` 生成并校验。

除内置账号外，登录页「立即注册」可自助注册（`/register`），注册页顶部可切换身份：

| 身份 | 注册方式 | 注册后状态 | 说明 |
|---|---|---|---|
| 学生 | 自助注册（公开） | 直接启用 | 填用户名/密码/姓名/学号/所属社团，注册成功自动登录 |
| 审核员（指导老师） | 自助注册（公开） | **待审核** | 老师无学号，选「拟指导社团」；需管理员在「用户管理 → 审核员申请」审批通过后才能登录 |
| 管理员 | **只能由已登录的管理员创建** | 直接启用 | 入口：「用户管理 → 新增管理员」；不开放自助注册 |

注册接口统一走 Redis 布隆过滤器初筛 + Redisson 分布式锁防并发重复提交，
最终由 `uk_username` / `uk_student_no` 唯一索引兜底；每次审批写入 `status_log`（`biz_type=USER`）留痕。

**忘记密码**：登录页「忘记密码？」进入 `/forgot`，用「用户名 + 注册手机号」接收 6 位短信验证码后重置密码。
未接入真实短信通道时（默认 `SMS_PROVIDER=log`，dev profile 的 `debug=true`），验证码会打印在后端日志并回传前端自动填入；
接入真实通道只需把 `SMS_PROVIDER` 设为 `http` 或 `aliyun-pnvs`，并配置对应环境变量，**不绑定任何厂商 SDK**。
重置成功后该用户此前签发的 JWT 立即失效（token 版本号 +1），旧页面需要重新登录。

---

## 2. 本地开发启动

### 2.1 准备数据库

```bash
mysql -uroot -p < database/schema.sql
mysql -uroot -p < database/seed.sql
```

`schema.sql` 会创建 `ctts_g01` 库；`seed.sql` 灌 23 条活动（覆盖 10 个状态）、11 条结项单等演示数据。

### 2.2 启动 Redis（后端强依赖）

注册接口使用 **Redisson 布隆过滤器 + 分布式锁** 做防重复注册，因此后端启动前必须先有 Redis：

```bash
docker run -d --name g01-redis -p 6379:6379 redis:7-alpine
# 或本机已装 Redis：redis-server
redis-cli ping        # 期望 PONG
```

Redis 地址在 `application.yml` 的 `spring.data.redis`（默认 `127.0.0.1:6379`，可用 `REDIS_HOST/REDIS_PORT` 覆盖）。

> 布隆过滤器在启动时会把 `sys_user` 中已有用户名全部预热（`BloomFilterWarmUpRunner`），
> 否则 seed.sql 直接写入的历史账号会被判为"不存在"。

### 2.3 启动 MinIO（票据存储，后端强依赖）

结项票据不再写本地目录，文件与元数据都存 MinIO。后端启动时会自动创建 `g01-receipts` bucket：

```bash
# 方式一：本机 MinIO（本项目验证用）
minio server D:\Minio\data --address :9000 --console-address :9001

# 方式二：Docker
docker run -d --name g01-minio -p 9000:9000 -p 9001:9001 \
  -e MINIO_ROOT_USER=minioadmin -e MINIO_ROOT_PASSWORD=minioadmin \
  -v minio-data:/data minio/minio:RELEASE.2024-10-13T13-34-11Z server /data --console-address ":9001"
```

- API：<http://localhost:9000>　控制台：<http://localhost:9001>（默认 `minioadmin/minioadmin`）
- 后端环境变量：`MINIO_ENDPOINT=http://127.0.0.1:9000`、`MINIO_ACCESS_KEY`、`MINIO_SECRET_KEY`、`MINIO_BUCKET`

### 2.4 启动后端

```bash
cd backend
export DB_HOST=127.0.0.1 DB_PORT=3306 DB_NAME=ctts_g01 DB_USER=root DB_PASSWORD=你的密码
export JWT_SECRET=至少32字节的密钥
export SPRING_PROFILES_ACTIVE=dev
export MINIO_ENDPOINT=http://127.0.0.1:9000 MINIO_ACCESS_KEY=minioadmin MINIO_SECRET_KEY=minioadmin
mvn spring-boot:run          # 或 mvn -DskipTests package && java -jar target/g01-club-platform.jar
```

- 健康检查：<http://localhost:8080/api/health> → `{"code":200,"data":{"status":"UP","db":"UP"}}`
- 接口文档（Knife4j）：<http://localhost:8080/doc.html>
- OpenAPI JSON：<http://localhost:8080/v3/api-docs>

### 2.5 启动前端

```bash
cd frontend
npm install
npm run dev        # http://localhost:5173，/api 由 Vite proxy 转发到 8080
npm run build      # 产物在 dist/，可直接放 Nginx
```

---

## 3. 环境变量

`application.yml` 只写占位，敏感项全部来自环境变量：

| 变量 | 说明 | 默认（仅 dev） |
|---|---|---|
| `DB_HOST` | 数据库主机 | `localhost` |
| `DB_PORT` | 端口 | `3306` |
| `DB_NAME` | 库名 | `ctts_g01` |
| `DB_USER` | 账号 | `root` |
| `DB_PASSWORD` | 密码 | 无（必须注入） |
| `JWT_SECRET` | JWT 密钥，**≥32 字节**；dev/prod 均无默认值，缺失即启动失败 | 无（必须注入） |
| `JWT_EXPIRE_HOURS` | Token 有效期 | `24` |
| `SPRING_PROFILES_ACTIVE` | `dev` / `prod` | `dev` |
| `REDIS_HOST` / `REDIS_PORT` | Redis 地址（布隆过滤器/分布式锁/验证码） | `127.0.0.1` / `6379` |
| `SMS_PROVIDER` | 短信通道：`log`（只打日志）/ `http`（POST 到自定义网关）/ `aliyun-pnvs`（阿里云短信认证） | `log` |
| `SMS_DEBUG` | 是否把验证码回传前端（仅演示用，生产必须 `false`） | `false`（dev profile 为 `true`） |
| `SMS_IP_LIMIT_PER_MINUTE` | 同一 IP 每分钟发码上限，`<=0` 关闭 | `5` |
| `SMS_HTTP_URL` / `SMS_HTTP_TOKEN` | `provider=http` 时的网关地址与令牌 | 空 |
| `ALIYUN_SMS_AK_ID` / `ALIYUN_SMS_AK_SECRET` | `provider=aliyun-pnvs` 的 RAM 凭据，**只放环境变量/本地 `.env.local`** | 空 |
| `ALIYUN_SMS_SIGN_NAME` / `ALIYUN_SMS_TEMPLATE_CODE` | 号码认证服务控制台「系统赠送」的签名与模板 | 空 |
| `APPLY_LIMIT` | 单次活动经费上限 | `5000` |
| `START_AHEAD_HOURS` | 活动开始前可点击「开始活动」的小时数 | `24` |
| `UPLOAD_MAX_SIZE` | 单文件大小上限（字节） | `20971520`（20MB） |
| `MINIO_ENDPOINT` | MinIO 地址（带 http/https） | `http://127.0.0.1:9000` |
| `MINIO_ACCESS_KEY` / `MINIO_SECRET_KEY` | MinIO 凭据 | `minioadmin`（仅 dev） |
| `MINIO_BUCKET` | 票据 bucket，启动时自动创建 | `g01-receipts` |

> `application-dev.yml` 与 `application-prod.yml` 对 `DB_PASSWORD`、`JWT_SECRET` **都不提供有效默认值**，
> 未注入时启动失败，避免弱密钥、误连本地库或把真实口令打进镜像。

---

## 4. Docker Compose 部署

```bash
cp .env.example .env      # 修改其中的密码与 JWT 密钥；.env 已被 .gitignore 忽略
docker compose config     # 语法与变量替换检查
docker compose up -d --build
docker compose ps         # mysql / redis / backend / frontend 四个服务 healthy
curl -i http://localhost:8081/api/health
```

- 仅把 **frontend 映射到宿主 8081**，backend 8080、mysql 3306、redis 6379 不对宿主暴露
- 自定义网络 `g01-net`，backend 网络别名 `g01-backend`，与前端 `nginx.conf` 中的
  `proxy_pass http://g01-backend:8080` 一致，因此 **同一份前端镜像在 compose 与 K8s 中都能解析后端**
- 具名卷 `mysql-data` 保证容器重建后数据不丢；`docker compose down -v` 才会清空
- `redis` 服务是后端的硬依赖（注册布隆过滤器、验证码、分布式锁），healthcheck 用 `redis-cli ping`
- 票据文件存 MinIO 桶 `g01-receipts`；后端启动时自动创建 bucket
- `minio` 服务放在 `minio` profile 下（本机 Docker Hub 拉不到该镜像时默认不启动），默认由宿主机
  `minio.exe` 在 9000 端口提供存储，backend 经 `host.docker.internal:9000` 访问，启动脚本：
  `powershell -File .\scripts\start-minio.ps1`
- 需要容器化 MinIO 时：`docker compose --profile minio up -d`，并在 `.env` 里设置
  `MINIO_ENDPOINT=http://g01-minio:9000`

> 票据存储说明：文件与元数据都在 MinIO，不再写服务器本地目录；后端启动时自动创建 bucket。
> K8s 部署同样只需把 `MINIO_ENDPOINT` 指向集群内/外部 MinIO，多副本天然共享。

数据持久化验证（两种结果都要留证据）：

```bash
docker compose rm -sf mysql && docker compose up -d mysql   # 卷保留，行数不变
docker compose down -v                                      # 卷删除，行数归零
```

---

## 5. Kubernetes 部署

前置：minikube（`--cpus=4 --memory=8192 --driver=docker`）或 kind/k3s，启用 `ingress` 与 `metrics-server`。

```bash
# 1) 构建并导入镜像
docker build -t g01-web:v1 ./frontend
docker build -t g01-api:v1 ./backend
minikube image load g01-web:v1 && minikube image load g01-api:v1

# 2) 创建真实 Secret（不要提交）
kubectl -n enterprise-g01 create namespace enterprise-g01
kubectl -n enterprise-g01 create secret generic g01-secret \
  --from-literal=db-user=ctts_g01 \
  --from-literal=db-password='真实密码' \
  --from-literal=jwt-secret='至少32字节的密钥' \
  --from-literal=mysql-root-password='真实root密码' \
  --from-literal=minio-root-user='minioadmin' \
  --from-literal=minio-root-password='MinIO密码'

# 3) 按 00→10 顺序 apply（先存储、MySQL、Redis，再 backend，最后 frontend）
kubectl apply -f k8s/00-namespace.yaml
kubectl apply -f k8s/01-configmap.yaml
kubectl apply -f k8s/03-mysql-pv-pvc.yaml
kubectl apply -f k8s/04-mysql.yaml
kubectl -n enterprise-g01 rollout status deploy/g01-mysql --timeout=180s
kubectl apply -f k8s/10-redis.yaml
kubectl apply -f k8s/09-minio.yaml
kubectl -n enterprise-g01 rollout status deploy/g01-minio --timeout=180s
kubectl apply -f k8s/05-backend.yaml
kubectl -n enterprise-g01 rollout status deploy/g01-backend --timeout=180s
kubectl apply -f k8s/06-frontend.yaml
kubectl apply -f k8s/07-ingress.yaml
kubectl apply -f k8s/08-hpa.yaml

# 4) 验证
kubectl -n enterprise-g01 get deploy,svc,ep,pvc -o wide
kubectl -n enterprise-g01 get pods
# NodePort 在 Windows 宿主机不可直达，用 port-forward 验证 Ingress 路由
kubectl -n ingress-nginx port-forward svc/ingress-nginx-controller 8082:80
curl -H "Host: g01.course.local" http://127.0.0.1:8082/api/health
```

> 离线/内网环境（Docker Hub、registry.k8s.io 不可达）时，把基础镜像从国内源拉取后用
> `minikube image load` 预载，`kubectl apply -f k8s/` 不递归子目录，`k8s/local/` 下是本机替代方案：
> `minio-external.yaml`（MinIO 跑在宿主机）、`ingress-admission-jobs.yaml`（去掉镜像 digest 固定）。
> 该场景的完整步骤与验证结果见 `docs/k8s-local-deployment.md`。

`/etc/hosts` 增加：`<集群入口IP> g01.course.local`。

> **启动顺序很重要**：前端 Nginx 启动时要解析 `g01-backend` 主机名，
> 若该 Service 尚不存在会报 `host not found in upstream`，因此必须 backend 就绪后再 apply frontend。

---

## 6. 验收自检命令

| 检查 | 命令 | 预期 |
|---|---|---|
| 后端构建 | `cd backend && mvn -DskipTests package` | `BUILD SUCCESS`，产出 `target/g01-club-platform.jar` |
| 后端单元测试 | `cd backend && mvn test` | 18/18 通过（Lua、发码补偿、票据存储/一次性流/删除） |
| 前端构建 | `cd frontend && npm run build` | `✓ built in Ns`，产出 `dist/` |
| 数据库 | `mysql -uroot -p < database/schema.sql && mysql -uroot -p < database/seed.sql` | 8 张表，activity 23 行 |
| 接口冒烟 | `node scripts/api-smoke-test.mjs` | 42/42 通过 |
| 前端 E2E | `cd frontend && npm run preview` 后 `node scripts/ui-smoke-test.mjs` | 24/24 通过，截图在 `docs/screenshots/` |
| 注册功能 E2E | `node scripts/ui-register-test.mjs` | 11/11 通过（入口、校验、匿名社团下拉、注册即登录、重复注册拦截） |
| 三角色注册链路 E2E | `node scripts/ui-role-register-test.mjs` | 16/16 通过（审核员注册→待审核→管理员审批→可登录；管理员创建管理员） |
| 忘记密码 E2E | `node scripts/ui-forgot-test.mjs` | 11/11 通过（发码、节流、错误码、重置、新旧密码登录） |
| 密码重置安全验证 | `node scripts/verify-password-reset.mjs` | 28/28 通过（并发计数、TTL、IP 限流、旧 token 失效） |
| 票据上传/预览接口 | `node scripts/file-upload-test.mjs` | 20/20 通过（上传、鉴权、伪造文件、结项引用、删除） |
| 票据上传/预览 E2E | `node scripts/ui-receipt-test.mjs` | 11/11 通过（上传→移除→重传→审批预览→下载），截图 `25~27-receipt-*.png` |
| Compose 语法 | `docker compose config` | 无报错，变量已替换 |
| K8s 清单 | `node scripts/check-k8s.mjs` | 32/32 通过 |
| K8s 服务端校验 | `kubectl apply --dry-run=client -f k8s/` | 通过，19 个对象（`evidence/03-k8s-deploy/03-kubectl-dry-run.txt`） |
| Compose 运行证据 | `docker compose up -d --build` 等 | 见 `evidence/02-compose/`，已真实启动并验证卷持久化 |
| 发布 / 回滚 / HPA / F1 | `evidence/05-release-rollback`、`06-hpa`、`07-incident` | 已真实执行并留存命令输出 |

---

## 7. 目录与关键文件

| 路径 | 说明 |
|---|---|
| `backend/src/main/java/com/g01/club/service/impl/ActivityServiceImpl.java` | 状态机主干（10 状态、乐观锁、事务） |
| `backend/src/main/resources/mapper/ActivityMapper.xml` | 多条件分页 + 联表 VO + CAS 状态更新 |
| `backend/src/main/java/com/g01/club/security/JwtInterceptor.java` | JWT 鉴权 + `@RequireRole` 接口级角色校验 + token 版本校验 |
| `backend/src/main/resources/lua/*.lua` | 原子计数（INCR+TTL）与验证码校验的 Lua 脚本，独立文件便于测试 |
| `backend/src/main/java/com/g01/club/config/RedisScripts.java` | 启动时加载 Lua 脚本，验证码与 token 版本号共用 |
| `backend/src/main/java/com/g01/club/service/impl/FileServiceImpl.java` | 票据业务：扩展名 + 文件头校验、随机 id、权限与元数据（存 MinIO） |
| `backend/src/main/java/com/g01/club/service/storage/MinioObjectStorage.java` | MinIO 适配：bucket 自动创建、put/get/exists/remove |
| `backend/src/main/java/com/g01/club/controller/FileController.java` | 上传 / 元数据 / 预览 / 下载 / 删除 5 个接口 |
| `frontend/src/components/FileUploader.vue` | 结项弹窗内的票据多选上传与移除 |
| `frontend/src/components/AttachmentList.vue` | 缩略图、图片弹窗预览、PDF iframe、按原文件名下载 |
| `frontend/src/router/guard.js` | 全局前置守卫（登录拦截、回跳、`meta.roles`） |
| `frontend/src/utils/request.js` | Axios 统一封装（相对路径、Token、统一解包、错误码处理） |
| `frontend/src/views/statistics/index.vue` | 统计看板（经费使用率等 7 项指标） |
| `k8s/01-configmap.yaml` | 由 `scripts/gen-k8s-configmap.mjs` 从 SQL 生成，勿手改 |

文档见 `docs/`：需求、前端设计、数据库设计、运行手册、操作记录、事故记录、业务流程记录、分工表、AI 使用说明。

---

## 8. 答辩与报告

| 文件 | 说明 |
|---|---|
| `G01-社团活动与经费申请平台-演示视频.mp4` | 原项目演示视频（3 分 17 秒，业务主流程） |
| `G01-Docker云原生答辩-5分钟.mp4` | Docker 课程答辩视频（5 分 36 秒，1920×1080，中文旁白）：镜像、Compose、K8s、发布回滚、HPA、F1、证据链 |
| `G01-社团活动与经费申请平台-答辩.pptx` | 原综合答辩演示 21 页（业务与全课程设计） |
| `G01-社团活动与经费申请平台-Docker云原生答辩.pptx` | Docker 课程专用答辩 16 页：镜像、Compose、K8s、发布回滚、HPA、F1、证据链 |
| `课程设计报告.docx` | 论文格式课程设计报告（45 页）：封面、中英文摘要、目录、10 章正文、参考文献、致谢、附录；第 6 章含真实 Docker/K8s 运行截图与数据，第 8 章为真实 F1 演练 |
| `课程设计报告（论文格式）.pdf` | 论文格式报告的 PDF 预览版（目录页码与当前排版一致） |
| `docs/contribution-table.md` | 成员分工表：陈俊哲（组长）、包博文、余海翔 |
| `docs/docker-defense-prep.md` | Docker 答辩复习提纲：概念题、项目追问、HPA 四类排查、F2–F5 迁移话术 |
| `docs/docker-video-script.md` | Docker 答辩视频口播稿 |

分工主线：陈俊哲负责后端状态机与经费事务、JWT 鉴权、K8s 部署与发布回滚；包博文负责前端页面与组件、统计看板、Compose / Nginx 编排；余海翔负责数据库与种子数据、审批三页、账号安全与票据存储、故障演练与文档。

> Docker 课程提交时请使用 **`G01-社团活动与经费申请平台-Docker云原生答辩.pptx`** 和 **`G01-Docker云原生答辩-5分钟.mp4`**；原 `...-答辩.pptx` 与 `...-演示视频.mp4` 是前期综合版本。
