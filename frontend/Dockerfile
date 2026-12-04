# 前端 Dockerfile — 使用 nginx 提供静态文件
# 两阶段构建：Node 构建 → nginx 服务

# ========== 构建阶段 ==========
FROM node:22-alpine AS builder

WORKDIR /build

# 先复制依赖文件利用缓存层
COPY package.json package-lock.json* ./
RUN npm ci

# 复制源码并构建
COPY . .
RUN npm run build-only

# ========== 服务阶段 ==========
FROM nginx:alpine

# 安装 curl 用于健康检查
RUN apk add --no-cache curl

# 复制自定义 nginx 配置
COPY nginx.conf /etc/nginx/conf.d/default.conf

# 复制构建产物
COPY --from=builder /build/dist /usr/share/nginx/html

# 暴露端口
EXPOSE 80

CMD ["nginx", "-g", "daemon off;"]
