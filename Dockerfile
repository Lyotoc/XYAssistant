# ===== 多阶段构建 =====

# 阶段1: 构建前端
FROM node:20-alpine AS frontend-build

WORKDIR /app/vue-code

# 设置 npm 镜像源
RUN npm config set registry https://registry.npmmirror.com

# 先复制依赖文件，利用缓存
COPY vue-code/package.json vue-code/package-lock.json ./
RUN npm ci

# 复制前端源码并构建
COPY vue-code/ ./
RUN npm run build:spring

# 阶段2: 构建后端 JAR
FROM eclipse-temurin:17-jdk-alpine AS backend-build

WORKDIR /app

# 配置阿里云 Maven 镜像
RUN mkdir -p /root/.m2 && echo '<?xml version="1.0" encoding="UTF-8"?><settings xmlns="http://maven.apache.org/SETTINGS/1.2.0" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:schemaLocation="http://maven.apache.org/SETTINGS/1.2.0 https://maven.apache.org/xsd/settings-1.2.0.xsd"><mirrors><mirror><id>aliyun</id><mirrorOf>central</mirrorOf><name>Aliyun Maven</name><url>https://maven.aliyun.com/repository/public</url></mirror></mirrors></settings>' > /root/.m2/settings.xml

# 先复制 Maven 配置和 pom.xml，利用 Docker 层缓存（pom 不变就不重下整套依赖）
COPY .mvn/ .mvn/
COPY mvnw mvnw.cmd pom.xml ./
RUN chmod +x mvnw

# 复制后端源码
COPY src/ src/

# 最后复制前端构建产物，避免被源码目录中的旧静态文件覆盖
COPY --from=frontend-build /app/src/main/resources/static/ src/main/resources/static/

# 构建 JAR（跳过测试）。
# 使用 BuildKit cache mount 把 Maven 本地仓库跨构建复用，
# 解决"每次新容器都重下依赖 ~298MB"的问题。
# 注意：只能挂 /root/.m2/repository，不能挂 /app/target——cache mount 的产物
# 在 RUN 结束就会被丢弃，跨阶段 COPY --from 会找不到 target/app.jar。
RUN --mount=type=cache,target=/root/.m2/repository,sharing=locked \
    ./mvnw package -DskipTests \
    && mv target/XianYuAssistant-*.jar target/app.jar

# 阶段3: 运行时镜像
FROM mcr.microsoft.com/playwright/java:v1.40.0-jammy

LABEL description="XianYuAssistant - 闲鱼自动化管理系统"

WORKDIR /app

# 安装健康检查工具并创建持久化目录
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && mkdir -p /app/dbdata /app/logs /app/uploads/publish

# 从构建阶段复制 JAR
COPY --from=backend-build /app/target/app.jar app.jar

# 暴露端口
EXPOSE 12400

# 环境变量
ENV JAVA_OPTS="-Xms256m -Xmx512m"
ENV SERVER_PORT=12400
ENV SPRING_DATASOURCE_URL=jdbc:sqlite:/app/dbdata/xianyu_assistant.db
ENV PLAYWRIGHT_BROWSERS_PATH=/ms-playwright

# 启动命令
ENTRYPOINT ["sh", "-c", "java ${JAVA_OPTS} -Dserver.port=${SERVER_PORT} -jar app.jar"]
