# 操作记录（Operation Record）

> 本文件记录 2026-12-15 在本机 Docker Desktop 与 minikube 上实际执行的运行期验证。  
> 环境：Windows 11 · Docker Desktop 28.3.3（Linux 容器）· minikube v1.39.0 · Kubernetes v1.37.0 · containerd 2.3.4。  
> 运行策略：先用 Compose 验证单机链路，再用 minikube 验证 K8s 部署、发布回滚、HPA 和 F1 故障。  
> 原则：只写真实执行结果；没有执行的内容不补“伪截图”。

## 0. 环境准备与边界

- 启动 Docker Desktop；Docker daemon 28.3.3 可用。
- 启动 minikube（Docker driver），启用 `ingress` 和 `metrics-server` addon。由于离线环境没有 registry digest，把 addon 镜像改成预载的纯 tag 镜像后再起控制器。
- 本次运行中，minikube 容器原本只有 2GiB/2CPU，MySQL + 2×Backend + Frontend + Redis 同时运行会触发 API 超时和探针失败。将 minikube 容器的 Docker 运行时限额调整为 5GiB/4CPU 后，集群恢复稳定；这是真实排障记录，不是把故障藏掉。
- MinIO 使用宿主机 `D:\Minio\minio.exe`（9000/9001），集群内用 `k8s/local/minio-external.yaml` 的 Service/Endpoints 映射进来；应用侧访问 `http://g01-minio:9000` 不变。
- 密钥：Compose 读取本地 `.env`（已 `.gitignore`）；K8s 用 `kubectl create secret` 在集群内创建 `g01-secret`，仓库只保留 `02-secret.example.yaml`。所有证据文件不保存真实密码/Token。

## 1. 镜像构建（已执行）

| 时间 | 命令 | 实际结果 | 证据 |
|---|---|---|---|
| 14:44 | `docker build --progress=plain -t g01-web:v1 ./frontend` | Node 构建 → Nginx 运行；`naming to .../g01-web:v1` | `evidence/01-image/02-build-web.txt` |
| 14:44 | `docker build --progress=plain -t g01-api:v1 ./backend` | Maven 构建 → JRE 运行；`naming to .../g01-api:v1` | `evidence/01-image/03-build-api.txt` |
| 14:46 | `docker image inspect g01-api:v1` | `User=app`；Env 中没有数据库密码/密钥；大小约 385MB | `evidence/01-image/01-images.txt` |
| 14:46 | `docker images` | `g01-web:v1` 约 50MB、`g01-api:v1` 约 385MB；业务镜像均非 latest | 同上 |
| 16:01 | 最终源码重建 `g01-api:v1` / `g01-api:v2`，导入 minikube 后 `rollout restart` | 镜像可启动；K8s 后端 2/2 Ready，`/api/health` 200；最终镜像 ID 以 `evidence/01-image/01-images.txt` 为准 | `evidence/01-image/01-images.txt`、`03-build-api.txt` |

结论：两个镜像均完成多阶段构建，运行阶段只保留 Nginx 或 JRE + jar。

## 2. Compose 验证（已执行）

| 时间 | 命令 | 实际结果 | 证据 |
|---|---|---|---|
| 14:44 | `docker compose config` | 配置解析成功；敏感项脱敏 | `evidence/02-compose/01-compose-config.txt` |
| 14:44 | `docker compose up -d --build` | mysql / redis / backend / frontend 启动；backend 等待依赖 healthy | `evidence/02-compose/02-up.txt` |
| 14:45 | `docker compose ps -a` | 四容器全部 `healthy`；只有 frontend 映射 `8081→80` | `evidence/02-compose/03-ps.txt` |
| 14:45 | `docker compose logs --timestamps mysql/redis/backend/frontend` | 日志带时间戳；backend 输出 `Started ClubApplication` | `evidence/02-compose/04-logs-*.txt` |
| 14:45 | 浏览器访问 `http://127.0.0.1:8081` | admin01 登录成功；工作台显示 23 条活动、27.75% 经费使用率 | `evidence/02-compose/06-ui-running.png` |
| 14:46 | `docker compose rm -sf mysql && docker compose up -d mysql` | 重建 MySQL 容器前后 `sys_user/activity/settlement` 均为 `12/23/11` | `evidence/02-compose/05-persistence.txt` |

说明：业务三服务为 frontend/backend/mysql；Redis 是后端的运行期硬依赖，也加入 Compose 且不对外暴露端口。MinIO 默认由宿主机提供，`minio` profile 为可选的容器化替代方案。

## 3. Kubernetes 部署（已执行）

| 时间 | 命令 | 实际结果 | 证据 |
|---|---|---|---|
| 14:57 | `kubectl apply --dry-run=client -f k8s/` | 19 个对象通过，退出码 0 | `evidence/03-k8s-deploy/03-kubectl-dry-run.txt` |
| 14:57 | `node scripts/check-k8s.mjs` | 32/32 项通过 | `evidence/03-k8s-deploy/04-manifest-check.txt` |
| 15:12 | 按顺序 apply Namespace/ConfigMap/PV/PVC/MySQL/Redis/MinIO/Backend/Frontend/Ingress/HPA | 全部创建成功；MySQL、Backend、Frontend 均 `successfully rolled out` | `evidence/03-k8s-deploy/05-apply.txt` |
| 15:13 | `kubectl -n enterprise-g01 get pods,deploy,svc,ep,pvc,hpa,ingress -o wide` | 6 个应用 Pod Ready；Endpoints 非空；PVC Bound；Ingress 有地址 | `evidence/03-k8s-deploy/06-resources.txt` |
| 15:13 | `kubectl -n enterprise-g01 describe pvc g01-mysql-pvc` | `Bound` 到 `g01-mysql-pv`，5Gi，RWO，`g01-local` | `evidence/03-k8s-deploy/07-pvc-describe.txt` |
| 15:13 | `port-forward + Host: g01.course.local` 请求 Ingress | `/api/health` 200 且 db=UP；`/` 返回前端 index.html | `evidence/03-k8s-deploy/08-ingress-test.txt` |
| 15:13 | `kubectl exec` 统计 MySQL 数据 | `sys_user=12 / activity=23 / settlement=11` | `evidence/03-k8s-deploy/09-db-rows.txt` |
| 15:30 | 截取终端界面 | 6 个 Pod Ready、Endpoints/Service、PVC Bound、HPA 2–4 | `evidence/03-k8s-deploy/11-terminal-k8s.png` |

关键验证点：Service selector 与 Pod labels 一致；Backend 通过 `g01-mysql` Service DNS 访问数据库；frontend 的 Nginx 通过 `g01-backend` 访问后端，同一份 `nginx.conf` 在 Compose/K8s 中通用。

## 4. 发布、异常发布、回滚与手动伸缩（已执行）

| 时间 | 动作 | 实际结果 | 证据 |
|---|---|---|---|
| 15:13 | 构建并导入 `g01-api:v2`（仅增加 OCI label） | `minikube image load g01-api:v2` 成功 | `evidence/05-release-rollback/01-build-v2.txt` |
| 15:15 | `kubectl set image deploy/g01-backend api=g01-api:v2` + `rollout status` | 从 v1 2/2 滚动到 v2 2/2，`successfully rolled out`；history 记录 revision 1/2 | `evidence/05-release-rollback/02-release-v2.txt` |
| 15:16 | `set image ... api=g01-api:v9-not-exist` | 新 Pod `ErrImagePull/ImagePullBackOff`；`rollout status` 超时；旧 v2 Pod 保持服务 | `evidence/05-release-rollback/04-bad-release.txt` |
| 15:18 | `kubectl rollout undo deploy/g01-backend` | `rolled back`；Pod 回到 v2；随后恢复 v1 基线 | `evidence/05-release-rollback/05-rollback.txt` |
| 15:27 | `kubectl scale deploy/g01-frontend --replicas=3`，再缩回 2 | 3/3 Ready、Endpoints 3 个；缩回后 2/2、Endpoints 2 个 | `evidence/05-release-rollback/03-manual-scale.txt` |

说明：v2 与 v1 共用业务源码，仅用 OCI label 区分，专门验证“镜像 tag 发布/回滚”机制；异常发布不改动旧 ReplicaSet，旧 Pod 仍服务，这是滚动更新的正常保护。

## 5. HPA 压测（已执行）

| 时间 | 动作 | 实际结果 | 证据 |
|---|---|---|---|
| 15:20 | `kubectl -n enterprise-g01 get hpa` / `top pods` | 压测前 2 副本、CPU 2%/60% | `evidence/06-hpa/01-before.txt` |
| 15:20 | `kubectl -n kube-system get pods -l k8s-app=metrics-server` / `kubectl top nodes` | metrics-server Running，指标 API 可用 | `evidence/06-hpa/02-metrics-server.txt` |
| 15:20–15:22 | `node scripts/hpa-load.mjs`（150s、40 并发、登录+查询混合） | 6387 次请求、42.3 rps、0 错误；CPU 最高 194% | `evidence/06-hpa/04-load-test.txt`、`05-during.txt` |
| 15:21 | `kubectl get hpa` | 2→4 副本，`SuccessfulRescale` 事件；4/4 时 CPU 102%→194% | `evidence/06-hpa/05-during.txt` |
| 15:30 | 停压后观察 | 4→3→2，最终 2 副本、CPU 1%/60% | `evidence/06-hpa/07-scaledown.txt` |
| 15:23 | 终端截图 | 4/4 副本、CPU 173%/60% | `evidence/06-hpa/08-terminal-hpa.png` |

结论：requests.cpu=250m 是 HPA 利用率的分母；60% 目标对应每 Pod 150m；metrics-server 不可用时 HPA 会显示 unknown 或 `FailedGetResourceMetric`。

## 6. 故障演练 F1（已执行）

- 故障类型：G01 % 5 = 1 → **F1 应用启动故障**；事件编号 **INC-G01-001**。
- 正式注入：Deployment 的 Backend 启动命令被覆盖为不存在的 jar（`/bin/sh -c "java -jar /app/app-missing.jar"`），Pod 0/1 且 `CrashLoopBackOff`、Last State Exit Code 1、日志 `Unable to access jarfile`。
- 注入方式、现象、日志/Events、根因、最小修复、恢复验证和预防措施：见 `docs/incident-record.md` 与 `evidence/07-incident/`。
- 本组对应故障已真实在 minikube 集群中执行；没有伪造 CrashLoopBackOff 截图。

## 7. 证据文件索引

| 证据目录 | 主要内容 |
|---|---|
| `evidence/01-image/` | 镜像构建日志、镜像清单、非 root 运行、多阶段构建 |
| `evidence/02-compose/` | Compose config/up/ps/logs、UI 截图、MySQL 卷持久化 |
| `evidence/03-k8s-deploy/` | dry-run、32 项断言、部署输出、Pod/Service/Endpoints/PVC/Ingress、终端截图 |
| `evidence/04-logs-events/` | Backend/Frontend/MySQL 日志、describe、Events、--previous 说明 |
| `evidence/05-release-rollback/` | v2 构建与发布、异常发布、rollback、手动伸缩 |
| `evidence/06-hpa/` | metrics-server、HPA 配置、压测输出、扩容/缩容过程、终端截图 |
| `evidence/07-incident/` | F1 注入、Pod 状态、日志、describe、Events、恢复验证 |

## 8. 限制与下一步

1. MySQL 采用单副本 + Recreate + hostPath PVC，是课程教学方案，不是生产高可用；生产应使用 MySQL Operator / StatefulSet / 主从。
2. MinIO 本机以集群外服务接入；Redis 为单副本 emptyDir；HPA 只使用 CPU 指标。
3. SMS 默认 log 模式，票据对象存储依赖 MinIO，生产需要接入真实短信与持久化对象存储。
4. 提交前必须由三名成员分别完成真实 Git 提交，并用 `v1.0-final` 等 tag 冻结；当前仓库历史不能替代这一动作。
