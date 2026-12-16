# 事故记录 INC-G01-001（F1 应用启动故障）

> 组号 01 → `01 mod 5 = 1` → **F1 应用启动故障（CrashLoopBackOff）**  
> 发生环境：minikube v1.39.0 / Kubernetes v1.37.0，命名空间 `enterprise-g01`  
> 本记录来自 2026-12-15 的真实集群演练，证据见 `evidence/07-incident/`。

| 项 | 内容 |
|---|---|
| 事件编号 | INC-G01-001 |
| 标题 | Backend 启动命令被错误覆盖为不存在的 jar，容器直接退出并进入 CrashLoopBackOff |
| 级别 | P2（核心 API 不可用，数据未受影响） |
| 受影响服务 | `g01-backend`（全部副本；frontend 静态资源仍可访问，`/api` 不可用） |
| 发现时间 | 2026-12-15 15:45（压测/演示演练窗口） |
| 恢复时间 | 2026-12-15 15:47 |
| 发现人 | G01 值班同学（运维） |
| 影响范围 | STUDENT / REVIEWER / ADMIN 全部角色：登录、活动、审批、统计等 `/api` 接口不可用 |
| 数据影响 | 无；MySQL、Redis、MinIO 均正常，故障只在 Backend Pod 启动层 |
| 当前状态 | 已恢复，Backend 2/2 Ready，`/api/health` 200，登录 200 |

## 1. 注入方式

在 Deployment 上覆盖容器启动命令，使原本正确的 Dockerfile `ENTRYPOINT` 失效，改为启动一个不存在的 jar：

```bash
kubectl -n enterprise-g01 patch deployment g01-backend --type json \
  -p '[{"op":"add","path":"/spec/template/spec/containers/0/command",
       "value":["/bin/sh","-c","java -jar /app/app-missing.jar"]}]'

# 为了让所有副本都使用错误启动命令，先让旧副本退出，再拉起 2 个副本
kubectl -n enterprise-g01 scale deploy/g01-backend --replicas=0
kubectl -n enterprise-g01 scale deploy/g01-backend --replicas=2
```

> 说明：正常滚动更新时，由于 `maxSurge`，旧 Pod 会继续服务，单副本失败不会立刻造成全站不可用。本次演练为了让 CrashLoopBackOff 现象和业务影响清晰可见，先把副本收敛到 0 再用错误命令拉起，因此本次窗口内出现完全不可用。这个操作在事故记录中如实披露，不把它说成“自动发生的全站故障”。

## 2. 业务现象

- 2026-12-15 15:45 起，前端页面可以打开，但登录和所有数据接口请求失败。
- 通过 Ingress 请求 `/api/health`：

```text
HTTP 503 Service Temporarily Unavailable
```

- `kubectl get pods -l app=g01-backend` 显示：

```text
NAME                          READY   STATUS             RESTARTS
g01-backend-8bb694dc4-4dqc7   0/1     CrashLoopBackOff   1 (7s ago)
g01-backend-8bb694dc4-p7gw4   0/1     CrashLoopBackOff   1 (7s ago)
```

## 3. 状态检查与日志/Events 证据

### 3.1 状态检查

```bash
kubectl -n enterprise-g01 get pods -l app=g01-backend -o wide
kubectl -n enterprise-g01 describe pod g01-backend-8bb694dc4-4dqc7
```

`describe` 的关键内容：

```text
Command:
  /bin/sh
  -c
  java -jar /app/app-missing.jar
State:          Waiting
  Reason:       CrashLoopBackOff
Last State:     Terminated
  Reason:       Error
  Exit Code:    1
Restart Count:  3
```

- Deployment 仍引用正确的镜像 `g01-api:v1`，说明不是镜像没构建、不是镜像拉取失败；问题在 Pod 启动命令覆盖。
- Startup、Readiness、Liveness 探针配置仍在，但容器在探针执行之前就已退出，所以本节证据以 `State/Last State/Events/Logs` 为主。
- `Restart Count` 随 kubelet BackOff 递增，`describe` 的 Events 出现 `BackOff restarting failed container api`。

### 3.2 容器日志

```text
$ kubectl -n enterprise-g01 logs g01-backend-8bb694dc4-4dqc7 --previous
Error: Unable to access jarfile /app/app-missing.jar
```

`--previous` 能取到上一容器日志，因为容器已经重启过；这与“Pod 从未成功启动、没有上一容器日志”的场景不同。

### 3.3 命名空间 Events

```text
$ kubectl -n enterprise-g01 get events --sort-by=.lastTimestamp
...
Warning  BackOff  pod/g01-backend-8bb694dc4-4dqc7  Back-off restarting failed container api
```

### 3.4 证据文件

| 证据 | 内容 |
|---|---|
| `evidence/07-incident/01-baseline.txt` | 注入前 Pod、`/api/health`、登录 200（响应中的 JWT 已脱敏） |
| `evidence/07-incident/02-injection.txt` | patch command、scale 0→2、注入后 Pod |
| `evidence/07-incident/03-crashloop.txt` | CrashLoopBackOff Pod、describe、当前/上一容器日志、Events、HTTP 503 |
| `evidence/07-incident/05-terminal-crashloop.png` | 真实终端截图：CrashLoopBackOff + 日志 + BackOff |
| `evidence/07-incident/04-recovery.txt` | 删除 command 覆盖、rollout 成功、健康 200、登录 200 |

## 4. 根因

Deployment 的 `spec.template.spec.containers[0].command` 被覆盖为：

```text
/bin/sh -c "java -jar /app/app-missing.jar"
```

镜像中不存在 `/app/app-missing.jar`。容器启动后立即以 Exit Code 1 退出，kubelet 按重启策略反复拉起；失败容器触发指数退避，Pod 表现为 `CrashLoopBackOff`。镜像本身的 `ENTRYPOINT` 是正确的，所以根因不在镜像、不在数据库、不在 Service 转发，而在 **Deployment 的启动命令配置**。

## 5. 最小修复

```bash
# 1) 删除错误的 command 覆盖，让镜像 ENTRYPOINT 恢复生效
kubectl -n enterprise-g01 patch deployment g01-backend --type json \
  -p '[{"op":"remove","path":"/spec/template/spec/containers/0/command"}]'

# 2) 等待滚动恢复
kubectl -n enterprise-g01 rollout status deploy/g01-backend --timeout=300s
```

如果 Deployment 的变更还未扩散，也可以直接用上一 revision 执行 `kubectl rollout undo deploy/g01-backend`；本次采用删除错误 command 的方式，恢复后 Pod 2/2 Ready。

## 6. 恢复验证

| 检查 | 实际结果 |
|---|---|
| `kubectl -n enterprise-g01 get pods -l app=g01-backend` | 2 个 Pod 均 `1/1 Running`，Restart Count 0 |
| `/api/health`（经 Ingress Host） | HTTP 200，`status=UP, db=UP` |
| admin01 登录 | HTTP 200，`role=ADMIN`（JWT 在证据中已替换为 `<REDACTED_JWT>`） |
| rollout status | `successfully rolled out` |

## 7. 预防措施

| 措施 | 本组落地/说明 |
|---|---|
| 审核 Deployment 的 `command/args` | 本次直接修改了 `command` 字段；后续在发布前用 `git diff` + `kubectl diff` 检查命令覆盖，避免误写 |
| 发布前干跑 | `kubectl apply --dry-run=client -f k8s/` 已通过；建议配合 `kubectl diff` 检查实际差异 |
| 监控 Pod 状态 | 发布后立即看 `get pods`、`rollout status`；出现 `BackOff` 或 `CrashLoopBackOff` 立即停止发布 |
| 可回滚 | 保持镜像 tag 不可变；启动命令错误可直接 `rollout undo` 或删除 command 覆盖 |
| 健康检查与探针 | Backend 保留 startup/readiness/liveness 探针；探针能发现应用未就绪，但容器在命令阶段直接退出时探针来不及生效，因此还需要状态/Events 监控 |
| 配置与镜像分离 | 启动命令错误属于清单配置，不属于镜像；所以不需要重新构建镜像即可修复或回滚 |

## 8. 补充观察：数据库配置错误（归档对照）

演练准备阶段还做了另一组 F1 可选项的对照：把 ConfigMap 的 `DB_HOST` 改成不存在的 `g01-mysql-x` 并重建 Pod，观察到 `/api/health` 503、startupProbe 失败、容器被重启；该组证据归档在 `evidence/07-incident/archive/01-injection.txt`。由于本次最终选择“启动命令错误”作为让 Pod 明确进入 CrashLoopBackOff 的主注入，其余归档文件只作为扩展观察，不作为 INC-G01-001 的主故障链。归档数据库故障不会用本事件的名义冒充集群现场。

> 结论：F1 的典型现象是容器反复启动失败。重启次数、Last State、BackOff 事件和容器日志是核心证据；只看 Deployment 的 `IMAGE` 列无法判断这类配置错误。
