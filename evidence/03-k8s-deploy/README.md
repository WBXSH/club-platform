# 03-k8s-deploy Kubernetes 部署证据

> 采集时间：2026-12-15 14:57–15:13（Asia/Shanghai）
> 集群：minikube v1.39.0 / Kubernetes v1.37.0 / containerd 2.3.4
> 命名空间：`enterprise-g01`
> 结论：清单 dry-run 通过，32/32 项静态断言通过；MySQL/Backend/Frontend/Redis 全部 Ready；Service Endpoints 非空；MySQL PVC 为 Bound；Ingress 按 Host `g01.course.local` 同时路由 `/api` 与 `/`。

## 文件与观察结论

| 文件 | 来源与命令 | 观察结论 |
|---|---|---|
| `03-kubectl-dry-run.txt` | `kubectl apply --dry-run=client -f k8s/` | 19 个对象通过客户端干跑，退出码 0 |
| `04-manifest-check.txt` | `node scripts/check-k8s.mjs` | 32/32 通过：selector、Service port/targetPort、探针、requests/limits、HPA、Ingress 等 |
| `05-apply.txt` | 按 00→10 顺序 `kubectl apply` 与 `rollout status` | Namespace、真实 Secret、ConfigMap、PV/PVC、MySQL、Redis、集群外 MinIO、Backend、Frontend、Ingress、HPA 全部创建或更新成功；两个 Deployment 均 `successfully rolled out` |
| `06-resources.txt` | `get nodes / pods / deploy / svc / ep / pvc / hpa / ingress` | 应用 Pod 全部 Running/Ready；`g01-backend` 2 个 Endpoint、`g01-frontend` 2 个 Endpoint、`g01-mysql` 1 个、`g01-redis` 1 个；HPA 可读取到 CPU 指标；Ingress ADDRESS 为 `192.168.49.2` |
| `07-pvc-describe.txt` | `kubectl -n enterprise-g01 describe pvc g01-mysql-pvc` | PVC `Bound` 到 `g01-mysql-pv`，容量 5Gi、RWO、StorageClass `g01-local` |
| `08-ingress-test.txt` | 经 `port-forward svc/ingress-nginx-controller 18081:80` 访问，`Host: g01.course.local` | `/api/health` 返回 200 且 `db=UP`；`/` 返回前端 index.html，证明 Ingress 路由正确 |
| `09-db-rows.txt` | `kubectl exec` 进入 MySQL 统计 | `sys_user=12 / activity=23 / settlement=11`，与 Compose 一致，证明 K8s 初始化数据成功 |

## 关键配置说明

- `MySQL`：1 副本、`strategy.type=Recreate`、PVC 5Gi RWO、Deployment 使用 `g01-mysql` Service DNS。
- `Backend`：2 副本、startup/readiness/liveness 三个探针、`requests.cpu=250m`、`limits.cpu=500m`、`DB_HOST=g01-mysql`。
- `Frontend`：2 副本、readiness/liveness 双探针、Nginx 反代 `g01-backend:8080`。
- `Secret`：仅仓库提交 `02-secret.example.yaml`；本次真实 Secret 用 `kubectl create secret` 创建，未保存明文，也未执行示例文件覆盖。部署命令因此逐文件 apply，不使用 `kubectl apply -f k8s/` 来覆盖 Secret。
- `MinIO`：由于本机访问 Docker Hub 受限，以 `k8s/local/minio-external.yaml` 将宿主机 MinIO（192.168.65.254:9000）映射进集群；Backend 侧仍使用 Service DNS `g01-minio:9000`，与应用清单一致。
- 本机 Ingress 控制器和 metrics-server 的 addon 镜像带 digest，离线预载镜像没有 repo digest。已改为纯 tag 的本地镜像（ingress）和加载的 metrics-server 镜像，控制面恢复正常。
- `archive/` 保存的是 2026-11-06 尚无集群时的历史尝试；当前结论以本目录 03–09 为准。

## 复现命令

```bash
kubectl apply --dry-run=client -f k8s/
node scripts/check-k8s.mjs
kubectl apply -f k8s/00-namespace.yaml
# 创建真实 g01-secret（略，见 README）
kubectl apply -f k8s/01-configmap.yaml
kubectl apply -f k8s/03-mysql-pv-pvc.yaml
kubectl apply -f k8s/04-mysql.yaml
kubectl -n enterprise-g01 rollout status deploy/g01-mysql --timeout=300s
kubectl apply -f k8s/10-redis.yaml
kubectl apply -f k8s/local/minio-external.yaml
kubectl apply -f k8s/05-backend.yaml
kubectl -n enterprise-g01 rollout status deploy/g01-backend --timeout=300s
kubectl apply -f k8s/06-frontend.yaml
kubectl -n enterprise-g01 rollout status deploy/g01-frontend --timeout=300s
kubectl apply -f k8s/07-ingress.yaml
kubectl apply -f k8s/08-hpa.yaml
```
