# 运行手册 Runbook

> 所有命令可直接复制执行。命令中的占位符（密码/密钥）请替换为真实值。

## 1. 本地（无 Docker）

### 1.1 初始化数据库

```bash
mysql -uroot -p < database/schema.sql
mysql -uroot -p < database/seed.sql
# 校验
mysql -uroot -p -e "USE ctts_g01; SELECT status, COUNT(*) FROM activity GROUP BY status;"
```

### 1.2 后端

```bash
cd backend
export DB_HOST=127.0.0.1 DB_PORT=3306 DB_NAME=ctts_g01 DB_USER=root DB_PASSWORD='<pwd>'
export JWT_SECRET='<至少32字节>'
export SPRING_PROFILES_ACTIVE=dev
mvn -DskipTests package
java -jar target/g01-club-platform.jar
```

验证：

```bash
curl -s http://127.0.0.1:8080/api/health
# {"code":200,"message":"success","data":{"status":"UP","db":"UP",...}}
```

### 1.3 前端

```bash
cd frontend
npm install
npm run dev            # http://localhost:5173（Vite proxy → 8080）
npm run build          # dist/
node ../scripts/serve-dist.mjs 4173 8080   # 用生产产物 + /api 反代做本地 E2E
```

### 1.4 自检脚本

```bash
cd backend && mvn test                 # 18 项单元测试（Lua、发码补偿、票据存储/流/删除）
node scripts/api-smoke-test.mjs        # 52 接口冒烟，42 项断言
node scripts/ui-smoke-test.mjs         # 真实浏览器 24 项断言 + 截图
node scripts/verify-password-reset.mjs # 28 项密码重置安全验证（需 Redis + seed 数据）
node scripts/file-upload-test.mjs      # 20 项票据上传/鉴权/删除/结项引用验证
node scripts/ui-receipt-test.mjs       # 11 项票据上传→移除→重传→审核预览 E2E
node scripts/check-k8s.mjs             # k8s 清单 32 项断言
node scripts/gen-k8s-configmap.mjs     # 由 SQL 重新生成 k8s/01-configmap.yaml
```

### 1.5 MinIO（票据对象存储）

票据文件与元数据都存在 MinIO，本地/测试环境必须先启动：

```bash
# 本机（已验证）
minio server D:\Minio\data --address :9000 --console-address :9001

# 或 Docker
docker run -d --name g01-minio -p 9000:9000 -p 9001:9001 \
  -e MINIO_ROOT_USER=minioadmin -e MINIO_ROOT_PASSWORD=minioadmin \
  -v minio-data:/data minio/minio:RELEASE.2024-10-13T13-34-11Z server /data --console-address ":9001"
```

- 健康检查：`curl http://127.0.0.1:9000/minio/health/live` → 200
- 后端启动时自动创建 bucket（默认 `g01-receipts`），日志出现 `MinIO 初始化完成`
- 上传报 `50000 票据保存失败` 时依次检查：MinIO 是否启动 → `MINIO_ENDPOINT` 是否可达 →
  `MINIO_ACCESS_KEY/SECRET_KEY` 是否正确 → bucket 是否被删除（重启后端会自动重建）
- 控制台：<http://localhost:9001>，可在 `g01-receipts/receipts/` 下看到 `{id}.png` 与 `{id}.json`

## 2. Docker Compose

```bash
cp .env.example .env      # 修改密码与 JWT 密钥
docker compose config     # 语法 + 变量替换校验
docker compose up -d --build
docker compose ps
docker compose logs --timestamps backend | head -50
curl -i http://localhost:8081/api/health

# 数据持久化：删容器重建，数据仍在
docker compose rm -sf mysql
docker compose up -d mysql
docker exec -it g01-mysql-1 mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -e "SELECT COUNT(*) FROM ctts_g01.activity;"
# 对比：卷删除后行数归零
docker compose down -v
docker compose up -d
```

### 常见问题

| 现象 | 原因 | 处理 |
|---|---|---|
| `backend` 反复 unhealthy | 数据库未就绪或密码错 | `docker compose logs backend`；确认 `.env` 与 mysql 初始化一致 |
| 前端 502 | backend 未 healthy | `docker compose ps` 看 depend_on 是否满足 |
| 首次启动慢 | MySQL 要执行 schema+seed | 等待 `start_period: 40s`，不要急着重启 |
| 中文乱码 | 连接串缺 `characterEncoding` | 后端已带 `useUnicode=true&characterEncoding=utf8` |

## 3. Kubernetes

### 3.1 集群准备

```bash
minikube start --cpus=4 --memory=8192 --driver=docker
minikube addons enable ingress
minikube addons enable metrics-server
```

### 3.2 构建与导入镜像

```bash
docker build -t g01-web:v1 ./frontend
docker build -t g01-api:v1 ./backend
minikube image load g01-web:v1
minikube image load g01-api:v1
# kind：kind load docker-image g01-web:v1 g01-api:v1
```

### 3.3 部署（严格按顺序）

```bash
kubectl apply -f k8s/00-namespace.yaml
kubectl -n enterprise-g01 create secret generic g01-secret \
  --from-literal=db-user=ctts_g01 \
  --from-literal=db-password='<pwd>' \
  --from-literal=jwt-secret='<32字节>' \
  --from-literal=mysql-root-password='<root pwd>' \
  --from-literal=minio-root-user='minioadmin' \
  --from-literal=minio-root-password='<MinIO 密码>'

kubectl apply -f k8s/01-configmap.yaml
kubectl apply -f k8s/03-mysql-pv-pvc.yaml
kubectl apply -f k8s/04-mysql.yaml
kubectl -n enterprise-g01 rollout status deploy/g01-mysql --timeout=180s

kubectl apply -f k8s/09-minio.yaml
kubectl -n enterprise-g01 rollout status deploy/g01-minio --timeout=180s

kubectl apply -f k8s/05-backend.yaml
kubectl -n enterprise-g01 rollout status deploy/g01-backend --timeout=180s

kubectl apply -f k8s/06-frontend.yaml   # 必须在 backend Service 就绪后
kubectl apply -f k8s/07-ingress.yaml
kubectl apply -f k8s/08-hpa.yaml
```

> **为什么前端要最后 apply**：Nginx 启动时会解析 `g01-backend` 主机名，
> 若该 Service 尚不存在，会因 `host not found in upstream "g01-backend"` 启动失败，
> 表现为 CrashLoopBackOff，容易误判成镜像问题。

### 3.4 验收

```bash
kubectl -n enterprise-g01 get pods -o wide
kubectl -n enterprise-g01 get deploy,svc,ep,pvc -o wide
kubectl -n enterprise-g01 get ingress
kubectl -n enterprise-g01 get endpoints            # 四个 Service 均非空
curl -H "Host: g01.course.local" http://$(minikube ip)/api/health
```

## 4. 发布与回滚

```bash
# 变更前快照
kubectl -n enterprise-g01 get deploy,pod -o wide

# 发布 v2（先构建 g01-api:v2 并 load 进集群）
docker build -t g01-api:v2 ./backend && minikube image load g01-api:v2
kubectl -n enterprise-g01 set image deploy/g01-backend api=g01-api:v2
kubectl -n enterprise-g01 rollout status deploy/g01-backend --timeout=180s
kubectl -n enterprise-g01 rollout history deploy/g01-backend

# 异常发布演示
kubectl -n enterprise-g01 set image deploy/g01-backend api=g01-api:v9-not-exist
kubectl -n enterprise-g01 get pods            # ImagePullBackOff
kubectl -n enterprise-g01 describe pod <pod>  # Events: Failed to pull image
kubectl -n enterprise-g01 get events --sort-by=.lastTimestamp | tail -30

# 回滚
kubectl -n enterprise-g01 rollout undo deploy/g01-backend
kubectl -n enterprise-g01 rollout status deploy/g01-backend --timeout=180s

# 手动伸缩
kubectl -n enterprise-g01 scale deploy/g01-frontend --replicas=3
kubectl -n enterprise-g01 get endpoints g01-frontend
kubectl -n enterprise-g01 scale deploy/g01-frontend --replicas=2
```

## 5. HPA 观测与压测

```bash
kubectl top nodes && kubectl -n enterprise-g01 top pods
kubectl -n enterprise-g01 get hpa
kubectl -n enterprise-g01 describe hpa g01-backend-hpa

# 终端 A：把 Ingress 暴露到本机 18081（Windows 不能直达 minikube 节点 IP）
kubectl -n ingress-nginx port-forward svc/ingress-nginx-controller 18081:80

# 终端 B：CPU 密集型压测（登录 BCrypt + 查询混合）
DURATION=150 CONCURRENCY=40 LOGIN_RATIO=0.35 node scripts/hpa-load.mjs
watch -n 5 'kubectl -n enterprise-g01 get pods,hpa'
```

未扩容时的排查顺序：

| 现象 | 判据 | 结论 |
|---|---|---|
| 负载不足 | `kubectl top pod` CPU 低、HPA `TARGETS` 正常但 < 60% | 加大并发/时长 |
| metrics-server 异常 | `kubectl top` 报 `Metrics API not available`；HPA Events 有 `unable to get metrics` | 重装 metrics-server，检查 APIService |
| 配置错误 | `TARGETS` 为 `<unknown>` | 补 `resources.requests.cpu` 或检查 `scaleTargetRef` 名字 |
| 集群资源不足 | 新 Pod `Pending`，Events `Insufficient cpu` | 扩节点或调低 requests |

## 6. 故障处置：应用启动失败（CrashLoopBackOff，INC-G01-001）

```bash
# 1) 确认现象
kubectl -n enterprise-g01 get pods -l app=g01-backend
kubectl -n enterprise-g01 describe pod <pod> | tail -40   # Last State: Terminated, Exit Code: 1

# 2) 取日志（容器从未成功启动时 --previous 会报 previous terminated container not found，属正常）
kubectl -n enterprise-g01 logs <pod> --previous
kubectl -n enterprise-g01 logs <pod>

# 3) 定位：是否有人覆盖了镜像 ENTRYPOINT
kubectl -n enterprise-g01 get deploy g01-backend -o jsonpath='{.spec.template.spec.containers[0].command}'

# 4) 最小修复：删除错误的 command 覆盖（本次 INC 主故障）
kubectl -n enterprise-g01 patch deployment g01-backend --type json \
  -p '[{"op":"remove","path":"/spec/template/spec/containers/0/command"}]'
kubectl -n enterprise-g01 rollout status deploy/g01-backend --timeout=300s

# 5) 验证
kubectl -n enterprise-g01 get pods -l app=g01-backend
kubectl -n enterprise-g01 get events --sort-by=.lastTimestamp | tail -20
curl -H "Host: g01.course.local" http://127.0.0.1:18081/api/health   # 先做 Ingress port-forward
```

> 对照：若 `ConfigMap DB_HOST` 被写错，会出现 `/api/health` 503 与 startupProbe 重启；本组把该观察归档在 `evidence/07-incident/archive/`。正式 INC-G01-001 的注入是“启动命令错误”，它能稳定复现 CrashLoopBackOff。任何密钥都通过环境变量/Secret 读取，不在命令历史或证据中打印。

详见 `docs/incident-record.md`（INC-G01-001）。

## 7. 备份与重置

```bash
# 备份
kubectl -n enterprise-g01 exec deploy/g01-mysql -- \
  mysqldump -uroot -p"$ROOT_PWD" --databases ctts_g01 > backup-$(date +%F).sql

# 重置（保留 PVC，仅清数据）
kubectl -n enterprise-g01 exec -it deploy/g01-mysql -- mysql -uroot -p -e "DROP DATABASE ctts_g01;"
kubectl -n enterprise-g01 rollout restart deploy/g01-mysql   # 重新执行 initdb
```
