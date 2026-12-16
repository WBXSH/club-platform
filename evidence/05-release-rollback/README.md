# 05-release-rollback 发布与回滚证据

> 采集时间：2026-12-15 15:13–16:01（Asia/Shanghai）
> 环境：minikube v1.39.0 / Kubernetes v1.37.0，命名空间 enterprise-g01
> 结论：`v1 → v2` 用 `kubectl set image` 完成滚动更新并成功；不存在的 `v9-not-exist` 造成新 Pod `ErrImagePull/ImagePullBackOff`，`rollout status` 超时；`rollout undo` 回滚到 v2，最后恢复到 v1 基线；frontend 手动 2→3→2，Endpoints 同步变化。

## 文件与观察结论

| 文件 | 来源与命令 | 观察结论 |
|---|---|---|
| `01-build-v2.txt` | `docker build --label org.opencontainers.image.version=v2 -t g01-api:v2 ./backend`、`minikube image load` | 构建成功并导入集群；v2 与 v1 共用业务源码，仅用 OCI label 区分，专门验证发布/回滚机制 |
| `02-release-v2.txt` | `kubectl set image deploy/g01-backend api=g01-api:v2`、`rollout status`、`rollout history` | 变更前 v1 2/2；更新后 v2 2/2；history 记录 revision 1（v1）/ revision 2（v2） |
| `03-manual-scale.txt` | `kubectl scale deploy/g01-frontend --replicas=3`，再回收 2 | frontend 2→3，Deployment READY 3/3，Endpoints 由 2 个变 3 个；再缩回 2，Endpoints 同步恢复 |
| `04-bad-release.txt` | `kubectl set image ... api=g01-api:v9-not-exist` | 新 Pod `ErrImagePull → ImagePullBackOff`；`rollout status --timeout=45s` 超时；Events 显示 `Failed to pull image`；旧 v2 Pod 仍服务，探针未执行 |
| `05-rollback.txt` | `kubectl rollout undo`、`rollout status`、后恢复 v1 | `rolled back`；Pod 镜像回到 v2；随后 `kubectl set image ... v1` 恢复稳定基线，最终 Pod 2/2 Ready |

## 关键说明

1. **v2 的差异**：本次 v2 与 v1 是同一份后端源码，构建时只增加 `org.opencontainers.image.version=v2` label。目的是验证 `kubectl set image`、滚动更新与回滚机制，不伪造“业务功能升级”。
2. **异常发布为什么不中断服务**：滚动更新默认 `maxSurge` 允许先创建一个新 Pod；新 Pod 拉不到镜像时不会进入 Ready，旧 v2 Pod 继续承接请求。异常影响是“发布卡住、容量冗余减少”，不是完全断服。
3. **探针**：镜像拉取失败发生在容器启动之前，Startup/Readiness/Liveness 探针不会执行；因此证据是 `describe`、Events、`rollout status` 和 Pod 状态，而不是探针日志。
4. **revision 编号**：`rollout undo` 会复用 ReplicaSet，history 中的 revision 号与 change-cause 标签可能随之复用/移动；判断实际版本应以 Pod 的 `image` 和 ReplicaSet image 为准。最初的 v1→v2 干净历史在 `02-release-v2.txt`。
5. **最终状态**：恢复 `g01-api:v1`，backend 2/2 Ready；HPA 仍指向同一 Deployment。

## 复现命令

```bash
# 离线构建 v2（业务代码不变，仅加 OCI label）
docker build --label org.opencontainers.image.version=v2 -t g01-api:v2 ./backend
minikube image load g01-api:v2

kubectl -n enterprise-g01 get deploy,pods -o wide
kubectl -n enterprise-g01 set image deploy/g01-backend api=g01-api:v2
kubectl -n enterprise-g01 rollout status deploy/g01-backend --timeout=240s
kubectl -n enterprise-g01 rollout history deploy/g01-backend

# 异常发布
kubectl -n enterprise-g01 set image deploy/g01-backend api=g01-api:v9-not-exist
kubectl -n enterprise-g01 get pods -l app=g01-backend
kubectl -n enterprise-g01 describe pod <bad-pod>
kubectl -n enterprise-g01 get events --sort-by=.lastTimestamp
kubectl -n enterprise-g01 rollout undo deploy/g01-backend
kubectl -n enterprise-g01 rollout status deploy/g01-backend --timeout=240s
```

> 说明：本目录在 2026-12-15 已真实执行并留存；如果重跑，应先确认镜像已导入且没有真实密钥进入命令历史。
