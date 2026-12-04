# 后端 Dockerfile — Spring Boot 应用
# 使用 Maven 多阶段构建减小最终镜像体积

# ========== 构建阶段 ==========
# 使用较旧的 Maven 3.8 镜像（已知 Lombok 自动发现工作正常）
FROM maven:3.8-eclipse-temurin-17 AS builder

WORKDIR /build
COPY pom.xml .
# 强制清除旧文件，确保 COPY 的是最新源代码
RUN rm -rf src target
COPY src ./src
RUN mvn clean package -DskipTests -B

# ========== 运行阶段 ==========
FROM eclipse-temurin:17-jre-alpine

WORKDIR /app

# 安装健康检查依赖（curl）
RUN apk add --no-cache curl

# 创建非 root 用户运行应用
RUN addgroup -S agentcraft && adduser -S agentcraft -G agentcraft

# 从构建阶段复制 jar 文件
COPY --from=builder /build/target/AgentCraft-Claw-0.0.1-SNAPSHOT.jar app.jar

# 设置时区和环境变量
ENV TZ=Asia/Shanghai
ENV JAVA_OPTS="-Xms512m -Xmx1024m -Djava.security.egd=file:/dev/./urandom"

EXPOSE 8080

USER agentcraft

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
