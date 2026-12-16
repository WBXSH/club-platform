# 04-logs-events 日志与事件证据

> 采集时间：2026-12-15 15:13（Asia/Shanghai）集群证据；目录内另有 2026-11-06 的本机功能测试历史证据
> 结论：Backend、Frontend、MySQL 日志均有时间戳；Backend Pod describe 能看到探针、资源与事件；`--previous` 在新建前端 Pod 上返回 `previous terminated container not found`，已如实记录；Events 能展示 Pod、HPA 与 Ingress 的真实过程。

## 文件与观察结论

| 文件 | 来源与命令 | 观察结论 |
|---|---|---|
| `01-logs-backend.txt` | `kubectl -n enterprise-g01 logs <backend-pod> --timestamps --tail=100` | Spring Boot 启动、JWT 初始化、MinIO 初始化、布隆过滤器预热；时间戳为 UTC，容器内 `TZ=Asia/Shanghai` |
| `02-logs-frontend.txt` | `kubectl -n enterprise-g01 logs <frontend-pod> --timestamps --tail=80` | Nginx 启动和探测请求；没有应用错误 |
| `03-logs-mysql.txt` | `kubectl -n enterprise-g01 logs <mysql-pod> --timestamps --tail=100` | MySQL 初始化、`/docker-entrypoint-initdb.d` 导入与就绪日志 |
| `04-describe-backend-pod.txt` | `kubectl -n enterprise-g01 describe pod <backend-pod>` | 三探针、requests/limits、Secret/ConfigMap 注入、Pod Conditions、Events |
| `05-events.txt` | `kubectl -n enterprise-g01 get events --sort-by=.lastTimestamp` | 包含 Pod 启动、HPA `SuccessfulRescale`、探针变化等真实事件；保留告警，不做伪造或删除 |
| `06-previous-logs.txt` | `kubectl -n enterprise-g01 logs <frontend-pod> --previous --timestamps` | 前端 Pod 新建未重启，输出 `previous terminated container "web" not found`；这是“没有历史日志”的预期结果，不是伪造 |
| `01-backend-startup.log` | 2026-11-06 本机 `java -jar` 启动日志 | 历史本地验证：同一份 jar 在 prod profile 启动成功，健康接口 db=UP |
| `02-api-smoke-result.txt` | 2026-11-06 本机 `scripts/api-smoke-test.mjs` | 历史接口冒烟 42/42 通过（含登录、主流程、异常分支、越权） |
| `03-ui-e2e-result.txt` | 2026-11-06 本机 `scripts/ui-smoke-test.mjs` | 历史浏览器端到端 24/24 通过 |

## 说明

- 本目录的证据分两类：`01-logs-backend.txt` 等为 **2026-12-15 集群运行期**证据；`01-backend-startup.log`、`02-api-smoke-result.txt`、`03-ui-e2e-result.txt` 为 **2026-11-06 本机功能验证**历史证据，时间较早但真实。
- 14:58–15:10 期间集群曾因 minikube 运行时内存不足出现探针超时，已通过扩大 minikube 运行时资源并重跑恢复；`05-events.txt` 中保留了这段超时告警，没有删除。恢复后的 Pod 状态见 `evidence/03-k8s-deploy/06-resources.txt`。
- 日志中的数据库密码只以 `<set to the key 'db-password' in secret 'g01-secret'>` 形式出现；未写入真实 Secret 值，未采集 Token。
- 采集命令：

```bash
kubectl -n enterprise-g01 get pods
kubectl -n enterprise-g01 logs <pod> --timestamps
kubectl -n enterprise-g01 describe pod <pod>
kubectl -n enterprise-g01 logs <pod> --previous
kubectl -n enterprise-g01 get events --sort-by=.lastTimestamp
```
