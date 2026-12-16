# 02-compose 编排证据

> 采集时间：2026-12-15 14:44–14:49（Asia/Shanghai）
> 采集环境：Docker Desktop 28.3.3 / Compose v2，宿主 MinIO 运行在 9000（票据对象存储）
> 结论：`docker compose config` 通过；`mysql / redis / backend / frontend` 正常启动并 healthy；重建 MySQL 容器后数据行数不变；只有 frontend 向宿主机暴露 8081。

## 文件与观察结论

| 文件 | 来源与命令 | 观察结论 |
|---|---|---|
| `01-compose-config.txt` | `docker compose config` | 语法与变量替换通过，退出码 0；敏感值已替换为 `<REDACTED_...>` |
| `02-up.txt` | `docker compose up -d --build` | 前端、后端镜像构建并启动；依赖 healthcheck 的启动顺序被正确等待 |
| `03-ps.txt` | `docker compose ps -a` | `g01-mysql-1`、`g01-redis-1`、`g01-backend-1`、`g01-frontend-1` 均为 healthy；只有 `g01-frontend-1` 有 8081→80 端口映射 |
| `04-logs-mysql.txt` | `docker compose logs --timestamps mysql` | MySQL 初始化、建库、加载 schema/seed 日志；时间戳为 UTC（容器 TZ 同时设置为 Asia/Shanghai） |
| `04-logs-redis.txt` | `docker compose logs --timestamps redis` | Redis `Ready to accept connections`，Healthcheck 通过 |
| `04-logs-backend.txt` | `docker compose logs --timestamps backend` | Spring Boot 使用 Java 21 启动，`Started ClubApplication in 4.754 seconds`，MinIO bucket 初始化、布隆过滤器预热完成；无启动错误 |
| `04-logs-frontend.txt` | `docker compose logs --timestamps frontend` | Nginx 启动并处理 `/healthz`、`/api/health` 请求 |
| `05-persistence.txt` | `docker compose rm -sf mysql` 后 `docker compose up -d mysql` | 删除并重建 MySQL 容器（保留命名卷 `g01_mysql-data`）前后，`sys_user / activity / settlement` 均为 12 / 23 / 11，证明数据持久化成功 |
| `06-ui-running.png` | 浏览器访问 `http://127.0.0.1:8081`，admin01 登录后截取工作台 | Compose 部署的三服务链路可用，页面显示 23 条活动、经费使用率 27.75%、预算占用率 12.75% |

## 说明（如实记录）

1. 业务基线要求 Frontend + Backend + MySQL 三个服务；本项目后端在运行期强依赖 Redis（注册布隆过滤器、验证码、分布式锁），因此 Compose 默认还会启动 `redis`；它不向宿主机暴露端口。
2. MinIO 是票据对象存储，本机 Docker Hub 拉取不到镜像时由宿主机 `minio.exe` 提供 9000 端口，`backend` 通过 `host.docker.internal:9000` 访问；`minio` 服务保留为 `minio` profile，启用时同样不向宿主机暴露端口。
3. “只对宿主机暴露 Frontend 端口”成立：`docker compose config` 中只有 `frontend.ports` 一条 `8081:80`。
4. 删除 MySQL 容器后，Hikari 连接池会出现短暂的 `Connection closed` 告警，随后自动恢复；执行健康检查确认 `status=UP`。这属于连接池重连，不影响命名卷持久化结论。

```bash
docker compose config
docker compose up -d --build
docker compose ps
docker compose logs --timestamps backend
docker compose rm -sf mysql && docker compose up -d mysql
```
