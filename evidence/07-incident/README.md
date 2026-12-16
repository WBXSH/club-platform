# 07-incident F1 应用启动故障证据

> 事件编号：INC-G01-001  
> 采集时间：2026-12-15 15:45–15:51（Asia/Shanghai）  
> 环境：minikube v1.39.0 / Kubernetes v1.37.0，命名空间 enterprise-g01  
> 结论：正式注入为 Backend 启动命令错误；2 个后端 Pod 均进入 **CrashLoopBackOff**，`/api/health` 返回 503；删除错误的 command 覆盖后恢复，`/api/health` 200、登录 200、2/2 Ready。

## 文件与观察结论

| 文件 | 来源与命令 | 观察结论 |
|---|---|---|
| `01-baseline.txt` | 注入前 `get pods`、`/api/health`、admin01 登录 | 2/2 Pod Running；健康 200；登录 200（响应中的 JWT 已脱敏为 `<REDACTED_JWT>`） |
| `02-injection.txt` | `kubectl patch deployment` 添加 `command`；`scale 0` 再 `scale 2` | 启动命令被覆盖为 `java -jar /app/app-missing.jar`；新 Pod 以错误命令拉起 |
| `03-crashloop.txt` | `get pods`、`describe pod`、`logs`、`logs --previous`、`get events` | 2 个 Pod 0/1 CrashLoopBackOff；State Waiting / Reason CrashLoopBackOff；Last State Terminated / Error / Exit Code 1；日志 `Error: Unable to access jarfile`；Events `BackOff restarting failed container`；`/api/health` 503 |
| `04-recovery.txt` | 删除 `command` 覆盖、`rollout status`、健康检查、登录 | `successfully rolled out`；健康 200；登录 200（JWT 已脱敏）；Pod 恢复 Running |
| `05-terminal-crashloop.png` | 真实终端截图 | 同时显示 CrashLoopBackOff、上一容器日志、State/Reason/Exit Code 与 BackOff |
| `06-final-state.txt` | 恢复后最终复核 | 6 个应用 Pod Running，HPA 2 副本且 CPU 指标有效，Service/Endpoints/PVC 正常，`/api/health` 200 |
| `archive/` | 2026-11-06 的本机 DB_HOST 故障复现，以及 2026-12-15 的 DB_HOST 对照观察 | 存留历史与补充观察，不作为本次 INC 的主故障链 |

## 主故障链（真实执行）

1. **注入**：Deployment Backend 容器的 `command` 被覆盖为 `/bin/sh -c "java -jar /app/app-missing.jar"`；为了让所有副本都采用错误命令，演练中先 `scale 0`，再 `scale 2`。
2. **现象**：2 个 Pod 均为 `0/1 CrashLoopBackOff`，`RESTARTS` 递增；Ingress `/api/health` 返回 503。
3. **证据**：describe 显示 `State: Waiting / Reason: CrashLoopBackOff`、`Last State: Terminated / Reason: Error / Exit Code: 1`；容器日志为 `Error: Unable to access jarfile /app/app-missing.jar`；Events 出现 `BackOff restarting failed container api`。
4. **根因**：Pod 清单中的启动命令写错，覆盖了镜像内正确的 ENTRYPOINT；镜像 `g01-api:v1` 本身可正常运行。
5. **最小修复**：删除 `command` 覆盖，让镜像 ENTRYPOINT 恢复，`rollout status` 成功；2/2 Ready，健康 200，登录 200。
6. **预防**：发布前审查 `command/args` 与 `kubectl diff`；发布后立即看 `rollout status` 与 Events；保留回滚能力。

## 说明

- 本次 CrashLoop 的直接原因是容器启动后立即退出（Exit Code 1），因此“探针”不会成为第一现场证据；探针配置仍存在于 describe 中。探针能发现未就绪，但不能替代对启动命令的检查。
- `archive/` 中保留了旧的本地 `DB_HOST` 故障复现与本次的 DB_HOST 对照观察；后者表现为 `/api/health` 503 与 startupProbe 失败，但未作为 INC-G01-001 的主故障链，避免把“辅助观察”冒充“CrashLoopBackOff 主证据”。
- 证据文件不含真实密码、真实密钥或有效 Token；所有登录响应中的 JWT 已替换为 `<REDACTED_JWT>`。

## 复现命令（正式故障）

```bash
kubectl -n enterprise-g01 get pods -l app=g01-backend
kubectl -n enterprise-g01 patch deployment g01-backend --type json \
  -p '[{"op":"add","path":"/spec/template/spec/containers/0/command",
       "value":["/bin/sh","-c","java -jar /app/app-missing.jar"]}]'
kubectl -n enterprise-g01 scale deploy/g01-backend --replicas=0
kubectl -n enterprise-g01 scale deploy/g01-backend --replicas=2
kubectl -n enterprise-g01 get pods -l app=g01-backend -o wide
kubectl -n enterprise-g01 describe pod <bad-pod>
kubectl -n enterprise-g01 logs <bad-pod> --previous
kubectl -n enterprise-g01 get events --sort-by=.lastTimestamp

# 恢复
kubectl -n enterprise-g01 patch deployment g01-backend --type json \
  -p '[{"op":"remove","path":"/spec/template/spec/containers/0/command"}]'
kubectl -n enterprise-g01 rollout status deploy/g01-backend --timeout=300s
```
