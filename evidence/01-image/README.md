# 01-image 镜像证据

> 采集时间：2026-12-15 14:44–16:06（Asia/Shanghai）
> 采集环境：Windows 11 + Docker Desktop 28.3.3（Linux 容器）
> 结论：前端、后端均完成多阶段构建，镜像标签为 `g01-web:v1` / `g01-api:v1`，后端运行用户为 `app`，无密码、Token 写入镜像。后端镜像在最终源码上做了一次重建，最终镜像 ID 与构建日志见 `01-images.txt`、`03-build-api.txt`。

## 文件与观察结论

| 文件 | 来源与命令 | 观察结论 |
|---|---|---|
| `01-images.txt` | `docker images`、`docker image inspect`、`docker history` | 两个 G01 镜像均带 `v1` 版本标签，大小约 50MB / 385MB；后端 `User=app`；镜像 Env 中没有数据库密码、JWT 密钥等敏感项 |
| `02-build-web.txt` | `docker build --progress=plain -t g01-web:v1 ./frontend` | 出现 `node:20-alpine` 的 `build` 阶段与 `nginx:1.25-alpine` 的运行阶段，最终 `naming to docker.io/library/g01-web:v1`；构建成功 |
| `03-build-api.txt` | `docker build --progress=plain -t g01-api:v1 ./backend` | 出现 `maven:3.9-eclipse-temurin-21` 的 `build` 阶段与 `eclipse-temurin:21-jre-alpine` 的运行阶段，最终 `naming to docker.io/library/g01-api:v1`；构建成功 |

## 多阶段与最小运行镜像依据

- 前端 Dockerfile：`FROM node:20-alpine AS build` 构建 `dist`，运行阶段只 `COPY --from=build /app/dist` 到 Nginx。
- 后端 Dockerfile：`FROM maven:3.9-eclipse-temurin-21 AS build` 打包，运行阶段只复制 `target/g01-club-platform.jar`。
- 两个服务目录均有 `.dockerignore`，排除 `node_modules`、`target`、`.env` 等。
- Compose 与 K8s 中只注入环境变量 / Secret，不在镜像层固化敏感信息。

## 复现命令

```bash
docker build -t g01-api:v1 ./backend
docker build -t g01-web:v1 ./frontend
docker images | grep g01
docker image inspect g01-api:v1 --format 'User={{.Config.User}} Entrypoint={{json .Config.Entrypoint}}'
```

> `g01-api:v2` 只用在后端发布/回滚证据中，构建方式见 `evidence/05-release-rollback/01-build-v2.txt`。
