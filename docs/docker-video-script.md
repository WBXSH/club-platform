# G01 Docker 云原生答辩视频口播稿（约 5 分钟）

> 配套 PPT：`G01-社团活动与经费申请平台-Docker云原生答辩.pptx`
> 视频标题：镜像、Compose、Kubernetes、发布回滚、HPA 与 F1 故障演练
> 录制建议：1080p / 16:9；每页按下方时长切页；语速正常，重点数字放慢。

| 页 | 画面 | 建议时长 | 口播稿 |
|---|---|---|---|
| 1 | 封面 | 18s | 大家好，我们是 G01 小组。今天汇报社团活动与经费申请平台的 Docker 云原生交付。我们不是只把系统跑起来，而是把它做成可构建、可编排、可发布、可回滚、可观察的交付物。 |
| 2 | 业务基线 | 20s | 系统面向高校社团活动和经费申请，包含三类角色、八张表、十个状态、五十二个 REST 接口。主流程从提交、审核、经费审批、执行到结项，非法流转会被拒绝。这是后续容器化和运维验证的业务基础。 |
| 3 | 双跑架构 | 22s | 浏览器只访问一个入口，前端 Nginx 把 /api 反向代理到后端，后端通过服务名访问 MySQL、Redis 和 MinIO。Compose 里的网络别名和 Kubernetes 里的 Service 都叫 g01-backend，所以同一份前端镜像不改代码就能双跑。 |
| 4 | 多阶段镜像 | 24s | 镜像是两份多阶段构建。前端用 Node 构建，运行阶段只保留 Nginx，约五十兆；后端用 Maven 构建，运行阶段只保留 JRE 和 jar，约三百八十五兆。后端以非 root 的 app 用户运行，依赖下载利用缓存，两个服务都有 dockerignore，镜像里没有密码和 Token。 |
| 5 | Compose | 26s | Compose 里 mysql、redis、backend、frontend 四个容器常驻，自定义网络 g01-net，MySQL 使用命名卷 mysql-data，healthcheck 配合 depends_on 控制启动顺序。宿主机只映射 frontend 的 8081 端口。实测删除并重建 MySQL 容器后，用户、活动、结项数据仍然是十二、二十三、十一行。 |
| 6 | Kubernetes | 26s | Kubernetes 部分有十一个清单、十九个对象，都落在 enterprise-g01 命名空间。当前六个应用 Pod 全部 Ready，后端两个、前端两个、MySQL 一个、Redis 一个；三个核心 Service 的 Endpoints 非空；MySQL 的 PVC 是 Bound；Ingress 用 g01.course.local 把 /api 转到后端，把根路径转到前端。 |
| 7 | MySQL 存储 | 22s | MySQL 按课程要求采用教学简化：单副本、ReadWriteOnce 的 5Gi PVC、Recreate 策略。原因是 RWO 卷不能被新旧 Pod 同时挂载，Recreate 先停旧再起新。生产环境应该使用 Operator、StatefulSet 或主从，这个边界我们会主动说明。 |
| 8 | 探针与配置 | 24s | 后端有三个探针：startup、readiness 和 liveness，都访问 /api/health；健康接口同时检查数据库，所以数据库不可用时 Pod 不会假健康。前端探 /healthz，MySQL 用 mysqladmin ping，Redis 用 redis-cli ping。配置上，普通项走 ConfigMap，密码和 JWT 走 Secret。 |
| 9 | 日志与事件 | 20s | 排障时先 get pods，再 describe、logs、get events，最后 exec 和 curl 验证。日志都带时间戳。需要上一容器日志就用 logs --previous；如果 Pod 新建未重启，会明确显示 previous terminated container not found，我们如实记录，不伪造历史日志。 |
| 10 | 发布 v1→v2 | 22s | 发布演示中，我们先把 g01-api 从 v1 更新到 v2，使用 kubectl set image，然后看 rollout status 和 rollout history。两个旧 Pod 逐步被新 Pod 替换，最终 2/2 Ready。为了保证可重复，v2 和 v1 共用业务源码，只加 OCI 版本标签，专门验证镜像 tag 的发布机制。 |
| 11 | 异常发布与回滚 | 24s | 异常发布把镜像改成不存在的 v9-not-exist。新 Pod 出现 ErrImagePull 和 ImagePullBackOff，rollout status 超时，Events 里能直接看到拉取失败。因为容器没有启动，探针不会执行，证据主要是 describe 和 Events。随后 rollout undo 回滚到 v2，最后恢复 v1 基线；异常期间旧 Pod 仍在服务。 |
| 12 | HPA | 26s | HPA 的目标是百分之六十 CPU，最小两个、最大四个。因为利用率等于实际 CPU 除以 requests.cpu，所以后端配置了 250 毫核。我们用一百五十秒、四十并发的登录和查询混合压测，完成六千三百八十七次请求，CPU 先到百分之一百零二，HPA 在十五点二十一分扩到四个，压测停止后回落到两个。 |
| 13 | F1 故障演练 | 24s | 本组对应 F1。我们采用允许的启动命令错误：把 Deployment 的启动命令覆盖成不存在的 jar。Pod 立刻以退出码 1 退出，反复重启，进入 CrashLoopBackOff。日志显示 Unable to access jarfile，Events 出现 BackOff。根因是清单里的启动命令写错，镜像本身没问题。删除错误命令后 rollout 恢复，两个 Pod Ready，健康检查 200。预防是发布前审查 command 和 args、看 rollout status 和 Events，并保留回滚能力。 |
| 14 | 证据链 | 18s | 七组证据在 evidence 目录：镜像、Compose、K8s 部署、日志事件、发布回滚、HPA 和 F1 故障。每次采集都有来源、时间和观察结论。dry-run 通过十九个对象，清单断言三十二项全过，日志和事件已脱敏，仓库只保留 secret 示例。 |
| 15 | 分工 | 14s | 三个人都参与前端、后端和部署。陈俊哲负责状态机和 Kubernetes 发布回滚，包博文负责前端统计和 Compose，余海翔负责数据库、账号安全和故障文档。我们都能指出自己负责的文件、命令和证据，而不是只背概念。 |
| 16 | 结束 | 12s | 最后总结：云原生交付的关键不是背命令，而是每一条配置都有依据、每一次发布都能验证、每一次故障都能回滚。当前 MySQL 和 Redis 仍是教学简化方案，下一步可以引入 Operator、监控告警和 GitOps。谢谢老师，欢迎追问。 |

> 配套视频 `G01-Docker云原生答辩-5分钟.mp4` 已按本稿生成，实际 5 分 36 秒（1920×1080，中文旁白）。口播中的数字必须与 `evidence/` 中对应输出一致；若重新运行压测或故障演练，请同步更新数字与截图。
