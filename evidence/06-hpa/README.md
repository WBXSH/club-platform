# 06-hpa 弹性伸缩证据

> 采集时间：2026-12-15 15:20–15:30（Asia/Shanghai）
> 集群：minikube / Kubernetes 1.37.0；metrics-server 已启用并可用
> 结论：HPA `g01-backend-hpa` 在 60% CPU 目标下由 2 副本扩到 4，压测结束后回落到 2；`requests.cpu=250m` 是利用率分母；压测期间 6387 次请求、42.3 rps、0 错误。

## 文件与观察结论

| 文件 | 来源与命令 | 观察结论 |
|---|---|---|
| `01-before.txt` | `get hpa / get deploy / get pods / top pods` | 压测前 HPA 2 副本、CPU 2%/60%，backend 2/2 Ready |
| `02-metrics-server.txt` | `kubectl -n kube-system get pods -l k8s-app=metrics-server`、`kubectl top nodes` | metrics-server Running，`kubectl top` 可返回节点 CPU/内存 |
| `03-hpa-config.txt` | `get hpa -o yaml`、`get deploy g01-backend -o jsonpath` | minReplicas=2、maxReplicas=4、CPU 60%、backend requests.cpu=250m |
| `04-load-test.txt` | `DURATION=150 CONCURRENCY=40 LOGIN_RATIO=0.35 node scripts/hpa-load.mjs` | 150.9s 完成 6387 次请求（登录 2247、查询 4140），42.3 rps，0 错误 |
| `05-during.txt` | 每 5 秒 `get hpa / get pods`，每 30 秒 `top pods` | 15:20:59 CPU 升到 102%，15:21:31 HPA 从 2 扩到 4；之后 CPU 最高 194% |
| `06-after-load.txt` | 压测结束后立即采集 | 4/4 副本，CPU 194%/60%，每个 Pod 约 366–498m；说明 HPA 已按 CPU 触发扩容 |
| `07-scaledown.txt` | 停止压测后每 15 秒观察 | 压测停止约 5 分钟后停止推荐高副本，随后 4→3→2；15:30:04 为 2 副本，CPU 1%/60% |
| `08-terminal-hpa.png` | 真实终端截图 | 4/4 副本、CPU 173%/60%、每 Pod 366–498m；与文件证据时间对应 |

## 为什么 requests.cpu 是前提

HPA 的 Resource CPU 指标使用 `Pod 实际 CPU / requests.cpu` 计算百分比。没有 `requests.cpu` 时，分母不存在，HPA 无法计算利用率，`TARGETS` 会显示 `<unknown>`，事件里出现 `FailedGetResourceMetric`。

本项目 backend：`requests.cpu: 250m`，60% 目标相当于每副本约 150m。压测使用登录（BCrypt）+ 业务查询混合，使 CPU 超过目标，成功触发 `SuccessfulRescale` 事件。

## 未扩容时的四类排查（答辩用）

1. **负载不足**：`kubectl top pods` 低于 60%，HPA `TARGETS` 正常显示但小于目标；条件 `ScalingActive=True`、`ValidMetricFound`。提高并发/时长或换 CPU 密集路径。
2. **metrics-server 异常**：`kubectl top` 报 `Metrics API not available`；`get apiservice v1beta1.metrics.k8s.io` 不 Available；HPA 事件 `FailedGetResourceMetric`、`did not receive metrics`。检查 metrics-server Pod / Endpoints / kubelet TLS 参数。
3. **配置错误**：`scaleTargetRef` 指向错误的 Deployment 或 namespace；或 backend 缺少 `requests.cpu`；`describe hpa` 的 `ScalingActive` 为 False。
4. **集群资源不足**：HPA 已把 desired replicas 调高，但新 Pod 处于 `Pending`；`describe pod` 事件出现 `Insufficient cpu/memory`。这是调度失败，不是 HPA 算不出来。

## 复现命令

```bash
kubectl -n kube-system get pods -l k8s-app=metrics-server
kubectl top nodes
kubectl -n enterprise-g01 get hpa
kubectl -n enterprise-g01 top pods -l app=g01-backend

# 终端 A
kubectl -n ingress-nginx port-forward svc/ingress-nginx-controller 18081:80
# 终端 B
DURATION=150 CONCURRENCY=40 LOGIN_RATIO=0.35 node scripts/hpa-load.mjs
```

> 本机压测通过 Ingress 入口访问；`scripts/hpa-load.mjs` 同时覆盖登录和查询，避免只压健康检查导致 CPU 不升。压测参数和结果在 `04-load-test.txt`。
