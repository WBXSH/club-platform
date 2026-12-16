# ---------- 构建阶段：Node 安装依赖并打包 ----------
FROM node:20-alpine AS build
WORKDIR /app

# 先只拷依赖清单，利用 Docker 层缓存；npm ci 锁定 lockfile 保证可复现
COPY package.json package-lock.json ./
RUN npm ci

COPY . .
RUN npm run build

# ---------- 运行阶段：只保留静态文件 + Nginx ----------
FROM nginx:1.25-alpine
RUN rm -rf /usr/share/nginx/html/*
COPY --from=build /app/dist /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf

EXPOSE 80

HEALTHCHECK --interval=30s --timeout=3s --retries=3 \
  CMD wget -qO- http://127.0.0.1/healthz >/dev/null || exit 1
