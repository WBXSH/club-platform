# Docker 云原生答辩准备（G01）

> 用途：个人笔答 + 口头追问的复习提纲。每题尽量回答「概念 → 本项目落点 → 证据文件 → 命令」。
> 答辩原则：只讲本组真实做过的内容；没有做过的（如 F2–F5）按迁移题回答「如何排查、如何恢复、如何预防」。
> 证据根目录：`evidence/`；本次真实运行时间：2026-12-15 14:44–15:2x（Asia/Shanghai）。

## 1. 30 秒讲清本组项目

- 系统：社团活动与经费申请平台，角色 STUDENT / REVIEWER / ADMIN，8 张表、10 个活动状态、52 个接口。
- 交付：前端 Vue 3、后端 Spring Boot 3.3 / Java 21、MySQL 8；Compose 单机部署与 minikube Kubernetes 部署。
- 镜像：`g01-web:v1`（Node → Nginx，约 50MB）、`g01-api:v1`（Maven → JRE，约 385MB），均多阶段、无敏感信息。
- K8s：`enterprise-g01` 命名空间；MySQL 1 副本 + RWO PVC + Recreate；Backend/Frontend 各 2 副本；Ingress `g01.course.local`；Backend HPA 2–4，CPU 目标 60%。
- 本组对应故障类型：G01 % 5 = 1 → **F1 应用启动故障**，事件编号 **INC-G01-001**。

## 2. 高频概念题（笔答）

### 2.1 镜像、层与 Dockerfile

**Q：Docker 镜像为什么适合交付？**
镜像包含应用代码、运行时和依赖，保证「构建一次、到处运行」；镜像由只读层组成，Dockerfile 每条指令生成一层，未变化的层可复用缓存。本组前端镜像最终只保留 `dist` 和 Nginx，后端只保留 JRE 与 jar。

**Q：什么是多阶段构建？为什么本组两个镜像都用？**
一个 Dockerfile 用多个 `FROM`，前面阶段装编译工具，后面阶段只复制产物。前端 `node:20-alpine AS build` → `nginx:1.25-alpine`；后端 `maven:3.9-eclipse-temurin-21 AS build` → `eclipse-temurin:21-jre-alpine`。好处是运行镜像不含 Node/npm 或 Maven，体积小、攻击面小。证据：`evidence/01-image/02-build-web.txt`、`03-build-api.txt`。

**Q：`COPY` 和 `ADD` 的区别？**
优先用 `COPY`，语义清晰；`ADD` 会自动解压 tar、支持 URL，行为不直观。本项目只用 `COPY`。

**Q：`CMD` 和 `ENTRYPOINT`？**
`ENTRYPOINT` 是固定入口，`CMD` 提供默认参数，命令行可覆盖 CMD。后端 `ENTRYPOINT ["java","-XX:MaxRAMPercentage=75","-Duser.timezone=Asia/Shanghai","-jar","/app/app.jar"]`，没有把配置写死，配置由环境变量注入。

**Q：为什么用 `.dockerignore`？**
减少构建上下文，避免把 `node_modules`、`target`、`.env`、`.git` 打进镜像，既提速又降低泄密/缓存失效风险。两个服务目录都有 `.dockerignore`。

**Q：为什么后端镜像里用 `USER app`？**
避免容器内 root 进程；Dockerfile 里 `adduser -S app` 后 `USER app`。`docker image inspect g01-api:v1 --format '{{.Config.User}}'` 输出 `app`（见 `evidence/01-image/01-images.txt`）。

**Q：镜像 tag 为什么不能全用 latest？**
latest 会漂移，同一条发布命令在不同时间部署不同内容，无法回滚。本项目业务镜像固定 `g01-api:v1`、`g01-web:v1`；发布 v2 时明确使用 `g01-api:v2`。

### 2.2 Compose

**Q：Compose 的作用？**
用一份 YAML 描述多容器应用，`up` 按依赖启动，服务名可在自定义网络内通过 DNS 互访。本组 `compose.yaml` 定义 `mysql / redis / backend / frontend`，MinIO 作为可选 profile 或宿主机服务。

**Q：命名卷和 bind mount 的区别？**
命名卷由 Docker 管理，生命周期独立于容器；bind mount 绑定宿主目录。MySQL 用命名卷 `mysql-data`，删除并重建容器后数据仍在（`evidence/02-compose/05-persistence.txt`：12/23/11 前后一致）。

**Q：`depends_on` 只能保证启动顺序吗？**
普通 `depends_on` 只保证启动顺序，不保证健康。本项目使用 `condition: service_healthy`，配合 `healthcheck`，让 backend 等 MySQL/Redis healthy，frontend 等 backend healthy。

**Q：为什么只暴露 frontend 的端口？**
宿主机只映射 `8081:80`；back-end 8080、MySQL 3306、Redis 6379 只在 `g01-net` 内访问。减少攻击面，前端 Nginx 统一反代 `/api`，浏览器只访问一个入口。

**Q：前后端服务名怎么解析？**
Compose 自定义网络内的服务别名 `g01-backend` 与 `frontend/nginx.conf` 的 `proxy_pass http://g01-backend:8080` 一致；K8s 中 Service 叫 `g01-backend`，同一份 Nginx 配置两种环境都能用。

**Q：本组为什么有 Redis？三服务要求怎么办？**
业务基线要求前端 + 后端 + MySQL；后端注册防重、验证码、分布式锁强依赖 Redis，因此作为运行依赖加入。Redis 不对外暴露；MinIO 是票据存储，本机镜像受限时使用集群外/宿主机 MinIO。答辩要如实说明：核心三服务是 frontend/backend/mysql，Redis/MinIO 是额外依赖，不是把三服务改掉。

### 2.3 Kubernetes

**Q：Pod、Deployment、ReplicaSet、Service、Ingress 的关系？**
Pod 是最小调度单元；Deployment 管理 ReplicaSet 和滚动更新；Service 给 Pod 提供稳定 ClusterIP 与 DNS；Ingress 是七层入口，按 Host/Path 转到 Service。本项目 Deployment 生成 Pod，Service 按 `app` 标签选中 Pod，Ingress 将 `/api` 转 `g01-backend:8080`、`/` 转 `g01-frontend:80`。

**Q：为什么 MySQL 用 Recreate + RWO PVC？**
教程/教学简化：单副本、RWO 卷不能被新旧 Pod 同时挂载，滚动更新时新 Pod 可能起不来，因此 `strategy.type: Recreate`，先停旧 Pod 再起新 Pod。生产 MySQL 一般用 Operator/StatefulSet/主从，本组不冒充生产高可用。

**Q：Liveness、Readiness、Startup 探针区别？**
- startup：给慢启动留窗口，成功后 liveness/readiness 才生效。
- readiness：决定是否进 Service Endpoints；失败只是摘流量，不重启。
- liveness：失败会重启容器。
本项目 backend startup/readiness/liveness 均访问 `/api/health`，且 `/api/health` 同时探测 DB，避免“假健康”；frontend 探 `/healthz`；MySQL 用 `mysqladmin ping`；Redis 用 `redis-cli ping`。

**Q：requests 与 limits？**
requests 是调度和 HPA 的基线，limits 是上限。HPA 的 CPU 利用率 = Pod 实际 CPU / requests.cpu；因此 backend 必须写 `requests.cpu: 250m`。没有 requests 时 HPA 的 TARGETS 可能是 `unknown`。

**Q：为什么 selector 必须和 Pod labels 一致？**
Service/Deployment 通过 label selector 关联对象。后端 Service 的 selector 是 `app: g01-backend`，Pod 模板也有 `app: g01-backend`；不一致时 Endpoints 为空，Service 无后端，访问 503/超时。证据：`evidence/03-k8s-deploy/06-resources.txt` 中 Endpoints 非空。

**Q：ConfigMap 和 Secret 的区别？**
ConfigMap 存普通配置，Secret 存敏感项（如密码、JWT 密钥），但 Secret 只是 base64，仍要配合 RBAC 与不入库。本项目 ConfigMap `g01-config` 存 DB_HOST、Redis 地址等；Secret `g01-secret` 存 DB 密码、JWT、MinIO 凭据；仓库只提交 `02-secret.example.yaml` 占位。不要把 Secret 当加密保险箱。

**Q：PV、PVC、StorageClass？**
PV 是集群级存储资源，PVC 是命名空间内的申请，PVC 绑定 PV。本项目 MySQL PV 5Gi、RWO、保留策略 Retain、`g01-local`；PVC 指定 volumeName 绑定，`kubectl get pvc` 为 Bound。生产应使用云盘 CSI / 动态供给，本项目是 hostPath 本地 PV 教学方案。

**Q：Ingress 和 Service 的区别？**
Ingress 做 L7 HTTP 路由（Host、Path、TLS），Service 做 L4 稳定访问/负载均衡。`g01.course.local` 的 `/api` 到 backend，`/` 到 frontend；Service 的 port 8080/80 与 targetPort 对应容器端口。

## 3. 本组项目追问清单

1. **本组数据库地址从哪来？** `k8s/01-configmap.yaml` 的 `DB_HOST: g01-mysql`，backend 通过 `envFrom` 注入；Service DNS 在命名空间内解析到 ClusterIP。证据：`05-backend.yaml`、`01-configmap.yaml`。
2. **如何证明 Endpoints 非空？** `evidence/03-k8s-deploy/06-resources.txt` 中 `g01-backend 10.244.0.66:8080,10.244.0.67:8080`、`g01-frontend` 2 个 IP、`g01-mysql` 1 个 IP。
3. **如何证明 PVC 已绑定？** `07-pvc-describe.txt`：Status Bound，Volume g01-mysql-pv，Capacity 5Gi，Access Modes RWO。
4. **Ingress 怎么验证？** `08-ingress-test.txt`：本机 `port-forward` ingress controller，带 `Host: g01.course.local`，`/api/health` 200 且 db=UP，`/` 返回 index.html。
5. **Compose 重建 MySQL 数据仍在怎么证明？** `05-persistence.txt`：`docker compose rm -sf mysql` 后重建，`sys_user/activity/settlement` 仍为 12/23/11。
6. **日志证据在哪？** `evidence/04-logs-events/01-logs-backend.txt`、`02-logs-frontend.txt`、`03-logs-mysql.txt`，均带时间戳；`--previous` 的说明在 `06-previous-logs.txt`。
7. **发布 v2 做了什么？** 构建并导入 `g01-api:v2`，`kubectl annotate` 记 change-cause，`kubectl set image deploy/g01-backend api=g01-api:v2`，`rollout status` 成功，`rollout history` 记录 revision。证据：`05-release-rollback/01-build-v2.txt`、`02-release-v2.txt`。
8. **异常发布怎么制造？** set image 到不存在的 `g01-api:v9-not-exist`，新 Pod 出现 `ErrImagePull/ImagePullBackOff`，`rollout status` 超时；events 显示 `Failed to pull image`。然后 `kubectl rollout undo` 回到 v2，再恢复 v1 基线。证据：`04-bad-release.txt`、`05-rollback.txt`。
9. **HPA 怎么证明真的扩了？** `06-hpa/05-during.txt`：15:20:21 2 副本、2%；15:20:59 CPU 102%，随后 15:21:31 变 4 副本；压测 150s 6387 请求、42.3 rps、0 错误（`04-load-test.txt`）。截图：`08-terminal-hpa.png`。
10. **为什么压测用登录接口？** 登录做 BCrypt 校验，是 CPU 密集路径；脚本混合 35% 登录 + 查询，才能触发 CPU HPA。脚本：`scripts/hpa-load.mjs`。
11. **本组 F1 怎么注入与恢复？** 正式注入采用“启动命令错误”：把 Backend Deployment 的 `command` 覆盖为不存在的 `java -jar /app/app-missing.jar`，Pod 进入 CrashLoopBackOff，日志为 `Error: Unable to access jarfile`，Events 出现 BackOff；修复是删除 command 覆盖并 `rollout status` 确认 2/2 Ready。正式证据见 `evidence/07-incident/03-crashloop.txt` 与 `05-terminal-crashloop.png`。数据库 `DB_HOST` 错误也做过对照观察（`/api/health` 503、startupProbe 重启），归档在 `evidence/07-incident/archive/`；正式 INC 以启动命令错误为准。
12. **哪些是教学简化，不要说成生产方案？** MySQL 单副本/Recreate/hostPath、Redis 单副本 emptyDir、MinIO 集群外、HPA 以 CPU 为唯一指标、课程环境无高可用。

## 4. HPA 不扩容时的四类区分（口述题）

1. **负载不足**：`kubectl top pods` 显示 CPU 低于 requests×60%，`kubectl get hpa` 的 TARGETS < 60%；HPA 条件 `ScalingActive=True, ValidMetricFound`。解决：增加压测并发/时长或换 CPU 密集接口。
2. **metrics-server 异常**：`kubectl top nodes/pods` 报 `Metrics API not available`；`kubectl get apiservice v1beta1.metrics.k8s.io` 非 Available；`kubectl -n kube-system logs deploy/metrics-server` 有 TLS/连接 kubelet 错误；HPA TARGETS `unknown`，事件 `FailedGetResourceMetric`。解决：检查 metrics-server Pod/Service/Endpoints、TLS 参数、节点网络。
3. **配置错误**：HPA 的 `scaleTargetRef` 指错 Deployment、namespace 错、backend 缺 `requests.cpu`、选择器/标签不匹配；`describe hpa` 的 `ScalingActive` 为 False，事件 `FailedComputeMetricsReplicas`。解决：核对 HPA 与 Deployment 名称、namespace、requests。
4. **集群资源不足**：HPA 已提高 desired replicas（`ScalingLimited=True`），但新 Pod `Pending`；`describe pod` 事件出现 `Insufficient cpu/memory`；`kubectl get nodes` 资源紧张。解决：清理资源/扩容节点/降低 requests；这跟 HPA 计算无关，是调度失败。

## 5. F2–F5 迁移题答题模板

> 统一结构：业务现象 → 状态检查 → 日志/Events 证据 → 根因 → 最小修复 → 恢复验证 → 预防。

- **F2 服务路由故障**：改 Service `selector` 使标签不匹配 → Endpoints 空 → 页面/接口 503。
  排查：`get svc -o yaml`、`get pods --show-labels`、`get endpoints`；证据：`kubectl describe svc`、Endpoints `<none>`。
  修复：恢复 selector 为 `app: g01-backend`；验证：Endpoints 有 IP，`curl /api/health` 200；预防：部署前比对 selector 与 Pod labels，发布后检查 Endpoints。
- **F3 发布镜像故障**：`kubectl set image ... g01-api:v9-not-exist` → `ErrImagePull/ImagePullBackOff`。
  排查：`get pods`、`describe pod`、`get events`；日志会报容器未启动。修复：改回存在的 tag 或 `rollout undo`；验证：Pod Ready、rollout status success；预防：发布前确认镜像已 push/load、tag 存在、pull secret 正确。
- **F4 存储故障**：把 PVC 的 capacity/accessModes/storageClassName 改成与 PV 不匹配 → PVC Pending。
  排查：`get pvc`、`describe pvc`（Events: no persistent volumes available）、`get pv`；修复：恢复 PVC/PV 匹配（容量、RWO、g01-local）后重新 apply；验证：PVC Bound、MySQL Ready、数据可读；预防：先检查 StorageClass/PV/PVC 三元组，PV/PVC 变更前 dry-run。
- **F5 弹性故障**：删除 backend `requests.cpu` 或使 metrics-server 不可用 → HPA TARGETS unknown。
  排查：`get hpa`、`describe hpa`（FailedGetResourceMetric）、`top pods`、metrics-server Pod/APIService；修复：补 `requests.cpu: 250m` 或恢复 metrics-server；验证：TARGETS 显示百分比、HPA 条件 ScalingActive=True；预防：把 requests.cpu 作为 HPA 前置断言，监控 metrics-server。

> 提醒：本组只做了 F1。以上 F2–F5 按“迁移”作答，不冒充本组现场经历；如老师追问，可以主动说明本组证据在 `evidence/07-incident`，F2–F5 的排查命令已按同一方法整理。

## 6. 本组最可能被追问的 10 个短答

1. 镜像为什么 50MB / 385MB？前端只留 Nginx + 静态文件；后端只留 JRE + jar，构建工具不在运行阶段。
2. 为什么后端不用 root？最小权限，降低容器逃逸风险；`USER app`。
3. 密码在哪？只在本地 `.env` / 集群 Secret；仓库只有 `.env.example` / `02-secret.example.yaml`。
4. 为什么只用 NodePort/port-forward？Windows 宿主机不能直达 minikube 节点，验证 Ingress 用 `port-forward` 并带 Host 头；真实环境把域名解析到入口 IP。
5. 为什么 MySQL 不用滚动更新？RWO + 单副本教学方案，Recreate 避免两 Pod 同时挂卷。
6. 为什么 readiness 和 liveness 都探 `/api/health`？健康接口同时验证 DB，且 startupProbe 避免 JVM 慢启动误杀。
7. HPA 为什么是 2–4 而不是 1–4？课程要求 minReplicas=2；生产按容量评估。
8. 压测为什么 0 错误？150s 6387 请求、登录 2247、查询 4140；见 `04-load-test.txt`。
9. 回滚怎么保证不丢服务？`rollout undo` 恢复上一版本 PodTemplate；异常 v9 的新 Pod 失败，原 v2 Pod 仍在（rolling update maxSurge）。
10. 证据里有没有真实密码？没有；Secret 未提交，证据中密码字段只出现 `<set to key ...>` 或 `<REDACTED_...>`。

## 7. 现场演示顺序（2 分钟）

1. 打开 Compose 页面 `http://127.0.0.1:8081`，展示登录后的工作台（截图见 `evidence/02-compose/06-ui-running.png`）。
2. 终端：`docker compose ps`（frontend/backend/mysql/redis healthy；只有 frontend 暴露 8081）。
3. 终端：`kubectl -n enterprise-g01 get pods,svc,pvc,hpa`；确认 6 个应用 Pod、Endpoints、PVC Bound、HPA 2–4。
4. 终端：`kubectl -n enterprise-g01 top pods`；通过 `kubectl logs` 展示后端启动日志含 `Started ClubApplication`。
5. 最后指出证据链：`evidence/01-image` → `02-compose` → `03-k8s-deploy` → `04-logs-events` → `05-release-rollback` → `06-hpa` → `07-incident`。
