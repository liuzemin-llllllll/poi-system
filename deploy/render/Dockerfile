# syntax=docker/dockerfile:1
# Render 免费 Docker Web Service 专用镜像：
# 前端静态资源由 nginx 提供并反代 /api 到本机 Spring Boot；数据库使用外部 TiDB Cloud（MySQL 协议）。
# 构建上下文为仓库根目录，Dockerfile 路径：deploy/render/Dockerfile

# ---------- 1. 前端构建 ----------
FROM node:20-alpine AS frontend
WORKDIR /fe
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
# Render 会把环境变量同时作为 build-arg 传入（见 Render Docs: Docker / Environment variable translation）
ARG VITE_AMAP_KEY=
ARG VITE_AMAP_SECURITY_CODE=
ARG VITE_API_BASE_URL=/api
ENV VITE_AMAP_KEY=$VITE_AMAP_KEY \
    VITE_AMAP_SECURITY_CODE=$VITE_AMAP_SECURITY_CODE \
    VITE_API_BASE_URL=$VITE_API_BASE_URL
RUN npm run build

# ---------- 2. 后端构建 ----------
FROM maven:3.8.8-eclipse-temurin-8 AS backend
WORKDIR /build
COPY backend/pom.xml backend/maven-settings.xml ./
COPY backend/src ./src
RUN mvn -B -s maven-settings.xml -DskipTests -Dmaven.test.skip=true clean package

# ---------- 3. 运行镜像 ----------
FROM eclipse-temurin:8-jre-jammy
ENV DEBIAN_FRONTEND=noninteractive TZ=Asia/Shanghai
RUN apt-get update \
 && apt-get install -y --no-install-recommends nginx curl \
 && rm -rf /var/lib/apt/lists/* \
 && rm -f /etc/nginx/sites-enabled/default

WORKDIR /app
COPY --from=backend /build/target/poi-system.jar /app/poi-system.jar
COPY --from=frontend /fe/dist /usr/share/nginx/html
COPY deploy/render/nginx.conf.template /app/nginx.conf.template
COPY deploy/render/start.sh /app/start.sh
RUN chmod +x /app/start.sh

# 512MB 免费实例：堆限制在 300MB 内，SerialGC 降低内存开销
ENV SERVER_PORT=8080 \
    SPRING_PROFILES_ACTIVE=prod \
    JAVA_OPTS="-Xms128m -Xmx300m -XX:MaxMetaspaceSize=96m -Xss256k -XX:+UseSerialGC -XX:+ExitOnOutOfMemoryError -Dfile.encoding=UTF-8 -Duser.timezone=Asia/Shanghai"
EXPOSE 10000
CMD ["/app/start.sh"]
