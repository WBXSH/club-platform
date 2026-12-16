# 本机 minikube 部署记录（G01）

> 采集时间：2026-12-01 09:20（Asia/Shanghai）
> 环境：Windows 11 + Docker Desktop 28.3.3（8GB/32C）+ minikube v1.39.0
> 集群：Kubernetes v1.37.0，containerd 2.3.4，4 vCPU / 4GiB

## 1. 集群

```text
minikube start --driver=docker --cpus=4 --memory=4096 \
  --base-image=docker.m.daocloud.io/kicbase/stable:v0.0.51 \
  --image-mirror-country=cn
```

```text
$ minikube status
type: Control Plane
host: Running
kubelet: Running
apiserver: Running
kubeconfig: Configured

$ kubectl get nodes
NAME       STATUS   ROLES           AGE   VERSION
minikube   Ready    control-plane   15m   v1.37.0
```

## 2. 网络限制与镜像处理

本机访问 Docker Hub（registry-1.docker.io）与 registry.k8s.io（实际解析到
`*.pkg.dev`）均被拒绝，直接 `docker pull` / kubelet 拉镜像会失败，因此全部镜像
先在宿主机拉取、再 `minikube image load` 预载：

| 镜像 | 来源 | 用途 |
|---|---|---|
| `g01-api:v1` | 本仓库 `backend/Dockerfile` 构建 | 后端 |
| `g01-web:v1` | 本仓库 `frontend/Dockerfile` 构建 | 前端 |
| `mysql:8.0.36` | Docker Hub（可用镜像源） | 数据库 |
| `redis:7-alpine` | Docker Hub（可用镜像源） | 布隆过滤器/验证码/分布式锁 |
| `gcr.io/k8s-minikube/kicbase:v0.0.51` | daocloud → 重打标签 | minikube 节点基础镜像 |
| `kindest/kindnetd:v20260820-69b56db7` | daocloud | CNI（不载入节点会 NotReady） |
| `registry.k8s.io/ingress-nginx/controller:v1.15.1` | 阿里云 google_containers → 重打标签 | Ingress 控制器 |
| `registry.k8s.io/ingress-nginx/kube-webhook-certgen:v1.6.9` | 同上 | admission 证书 |
| `registry.k8s.io/metrics-server/metrics-server:v0.9.0` | 同上 | HPA 指标 |

预载示例：

```bash
docker pull docker.m.daocloud.io/kindest/kindnetd:v20260820-69b56db7
docker tag docker.m.daocloud.io/kindest/kindnetd:v20260820-69b56db7 kindest/kindnetd:v20260820-69b56db7
minikube image load kindest/kindnetd:v20260820-69b56db7
```

## 3. 清单改动

1. **新增 `k8s/10-redis.yaml`**：后端强依赖 Redis（Redisson 布隆过滤器、验证码、分布式锁），
   原清单缺失会导致 backend 启动即 `RedisConnectionException`。同步在
   `k8s/01-configmap.yaml` 与生成脚本 `scripts/gen-k8s-configmap.mjs` 中增加
   `REDIS_HOST=g01-redis`、`REDIS_PORT=6379`。
2. **MinIO 走集群外**：`k8s/09-minio.yaml` 需要 `minio/minio` 镜像，本机所有镜像源均拒绝，
   改用 `k8s/local/minio-external.yaml`（无 selector 的 Service + Endpoints，指向宿主机
   `192.168.65.254:9000`，即 `host.minikube.internal`），backend 的 `MINIO_ENDPOINT`
   仍是 `http://g01-minio:9000`，清单无需改动。
3. **Ingress/镜像 digest**：addon 清单用 `image@sha256:...` 固定镜像，而 `image load`
   导入的镜像没有 repo digest，因此把 controller Deployment 与两个 admission Job 的镜像改为纯 tag
   （`k8s/local/ingress-admission-jobs.yaml` 重建 Job）。

## 4. 部署顺序与结果

```bash
kubectl apply -f k8s/00-namespace.yaml
kubectl apply -f k8s/01-configmap.yaml
kubectl -n enterprise-g01 create secret generic g01-secret ...   # 见 README §5
kubectl apply -f k8s/03-mysql-pv-pvc.yaml
kubectl apply -f k8s/04-mysql.yaml
kubectl apply -f k8s/10-redis.yaml
kubectl apply -f k8s/local/minio-external.yaml
kubectl apply -f k8s/05-backend.yaml
kubectl apply -f k8s/06-frontend.yaml
kubectl apply -f k8s/07-ingress.yaml
kubectl apply -f k8s/08-hpa.yaml
```

```text
$ kubectl -n enterprise-g01 get deploy,svc,ep,pvc
deployment.apps/g01-backend    2/2
deployment.apps/g01-frontend   2/2
deployment.apps/g01-mysql      1/1
deployment.apps/g01-redis      1/1

service/g01-backend    ClusterIP   10.97.142.243   8080/TCP
service/g01-frontend   ClusterIP   10.109.144.164  80/TCP
service/g01-minio      ClusterIP   10.109.115.252  9000/TCP,9001/TCP
service/g01-mysql      ClusterIP   10.97.208.33    3306/TCP
service/g01-redis      ClusterIP   10.108.30.14    6379/TCP

endpoints/g01-backend   10.244.0.13:8080,10.244.0.14:8080
endpoints/g01-frontend  10.244.0.15:80,10.244.0.16:80
endpoints/g01-minio     192.168.65.254:9000,192.168.65.254:9001
endpoints/g01-mysql     10.244.0.6:3306
endpoints/g01-redis     10.244.0.7:6379

persistentvolumeclaim/g01-mysql-pvc   Bound   g01-mysql-pv   5Gi   RWO
```

```text
$ kubectl -n enterprise-g01 get ingress
NAME          CLASS   HOSTS              ADDRESS        PORTS   AGE
g01-ingress   nginx   g01.course.local   192.168.49.2   80      4m

$ kubectl -n enterprise-g01 get hpa
NAME              REFERENCE                TARGETS      MINPODS   MAXPODS   REPLICAS
g01-backend-hpa   Deployment/g01-backend   cpu: 3%/60%  2         4         2
```

后端启动日志确认数据库种子与 MinIO 均正常：

```text
MinIO 初始化完成 endpoint=minio://g01-receipts bucket=g01-receipts
Started ClubApplication in 20.592 seconds
BloomFilterWarmUpRunner - 注册布隆过滤器预热完成：12 个用户名
```

## 5. 访问方式

Windows 宿主机无法直达 minikube 的 NodePort（192.168.49.2 在 Docker Desktop VM 内），
用 port-forward 验证/演示：

```bash
# 页面 + 接口（推荐给浏览器用）
kubectl -n enterprise-g01 port-forward svc/g01-frontend 8083:80
# 浏览器打开 http://127.0.0.1:8083

# 验证 Ingress 路由（带 Host 头）
kubectl -n ingress-nginx port-forward svc/ingress-nginx-controller 8082:80
curl -H "Host: g01.course.local" http://127.0.0.1:8082/api/health
curl -H "Host: g01.course.local" http://127.0.0.1:8082/
```

实测：

```text
GET  /api/health   -> {"code":200,"data":{"status":"UP","db":"UP"}}
GET  /              -> 200
POST /api/auth/login (student01/123456) -> {"code":200,"message":"登录成功"}
```

如需真正的 `http://g01.course.local`，用管理员权限执行 `minikube tunnel`，并在
`C:\Windows\System32\drivers\etc\hosts` 加 `127.0.0.1 g01.course.local`。

## 6. 已知限制（如实记录，答辩时说明）

1. `minikube addons list` 中 ingress 显示 disabled：addon 的镜像按 digest 固定，本机无法访问
   registry.k8s.io，改为预载镜像 + 纯 tag 引用后手动拉起；控制器、admission Job 均正常。
2. MinIO 未在集群内运行：镜像不可得，按「外部 S3/MinIO」模式接入，`09-minio.yaml` 保留原样
   供可联网环境使用。
3. `.env` 中多数值仍是 `change_me_*` 占位符，提交前应替换为真实随机值并重建 MySQL 卷；
   Secret 只存在于集群，不进入 Git。
4. 2026-12-01 当时压测/HPA、发布回滚、集群侧故障演练尚未执行；**2026-12-15 已全部补齐**，
   真实命令输出见 `evidence/05-release-rollback`、`evidence/06-hpa`、`evidence/07-incident`。

## 7. 重启与恢复（实测）

2026-12-01 09:35 发现 `minikube` 容器以退出码 **130（SIGINT）** 停止，kubelet/apiserver 全部
Stop，两个 port-forward 报 `error: lost connection to pod`。恢复步骤：

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\k8s-start.ps1
```

脚本做三件事：按原参数 `minikube start`（复用已预载镜像）；把 metrics-server 镜像从
`image@sha256` 改回纯 tag；等待 `enterprise-g01` 全部 Pod Ready。

> 注意：minikube 每次 start 会重新 apply 已启用的 addon，metrics-server 的镜像引用会被重置，
> 不修正则 HPA 显示 `cpu: <unknown>/60%`。ingress addon 处于 disabled，不会被重置。

恢复后实测：6 个应用 Pod 全部 1/1 Running，`g01-ingress` 正常，HPA 恢复上报
`cpu: 55%/60%`；port-forward 已改为失败自动重连的循环：
`kubectl -n enterprise-g01 port-forward svc/g01-frontend 8083:80`。

## 8. 2026-12-15 完整复跑（最新）

- 运行时资源：本次将 minikube 容器的 Docker 限额从 2GiB/2CPU 调到 5GiB/4CPU（节点可见资源仍为宿主提供的 8GiB/32CPU）。2GiB 限额不足以同时容纳 MySQL + 2×Backend + Frontend + Redis，曾导致探针超时和 API 超时；扩容后恢复稳定。
- Compose：4 个容器 healthy；重建 MySQL 容器前后数据行数 12/23/11 不变（`evidence/02-compose`）。
- K8s：Namespace/ConfigMap/Secret/PV/PVC/MySQL/Backend/Frontend/Redis/MinIO 外部/Ingress/HPA 全部部署；6 个应用 Pod Ready（`evidence/03-k8s-deploy`）。
- 发布：v1→v2 成功，v9-not-exist 异常发布 → ImagePullBackOff → rollout undo → 恢复 v1；frontend 手动 2→3→2（`evidence/05-release-rollback`）。
- HPA：2→4（CPU 60% 目标），压测 150s/6387 请求/0 错误，停压后 4→3→2（`evidence/06-hpa`）。
- F1：INC-G01-001，详见 `evidence/07-incident`。

