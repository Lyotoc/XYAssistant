#!/bin/bash

# XianYuAssistant 本地开发启动脚本
# 启动后端 (Spring Boot) + 前端 (Vue/Vite)

set -e

RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m'

PROJECT_DIR="$(cd "$(dirname "$0")" && pwd)"
BACKEND_PORT=12400
FRONTEND_PORT=5173

# 若未设置 JAVA_HOME，尝试从常见安装位置推断（不写死个人用户目录）
if [ -z "${JAVA_HOME:-}" ]; then
    for candidate in \
        "${HOME:-}/.sdkman/candidates/java/current" \
        /usr/lib/jvm/java-17-openjdk \
        /usr/lib/jvm/java-17-openjdk-amd64 \
        /usr/lib/jvm/java-21-openjdk \
        /usr/lib/jvm/java-21-openjdk-amd64; do
        if [ -x "$candidate/bin/java" ]; then
            export JAVA_HOME="$candidate"
            export PATH="$JAVA_HOME/bin:$PATH"
            break
        fi
    done
fi

echo -e "${BLUE}"
echo "╔════════════════════════════════════════════════════════╗"
echo "║         XianYuAssistant 本地开发启动                     ║"
echo "╚════════════════════════════════════════════════════════╝"
echo -e "${NC}"

# 检查 Java
if ! command -v java &> /dev/null; then
    echo -e "${RED}未找到 Java，请先安装 JDK 21${NC}"
    exit 1
fi

# 检查 Node
if ! command -v node &> /dev/null; then
    echo -e "${RED}未找到 Node.js，请先安装 Node.js >= 20${NC}"
    exit 1
fi

echo -e "${GREEN}✓ Java: $(java -version 2>&1 | head -1)${NC}"
echo -e "${GREEN}✓ Node: $(node -v)${NC}"
echo ""

# 安装前端依赖
if [ ! -d "$PROJECT_DIR/vue-code/node_modules" ]; then
    echo -e "${YELLOW}安装前端依赖...${NC}"
    cd "$PROJECT_DIR/vue-code"
    npm install
    cd "$PROJECT_DIR"
fi

# 构建前端到 Spring Boot 静态资源目录（跳过类型检查，仅构建）
echo -e "${BLUE}[1/3] 构建前端...${NC}"
cd "$PROJECT_DIR/vue-code"
npm run build:spring
cd "$PROJECT_DIR"
echo -e "${GREEN}✓ 前端构建完成${NC}"

# 启动后端
echo -e "${BLUE}[2/3] 启动后端 (端口 $BACKEND_PORT)...${NC}"
cd "$PROJECT_DIR"
./mvnw spring-boot:run -Dspring-boot.run.arguments="--server.port=$BACKEND_PORT" &
BACKEND_PID=$!

# 等待后端启动（首次运行需下载依赖，可能较慢）
echo -e "${YELLOW}等待后端启动（首次可能需要几分钟下载依赖）...${NC}"
for i in {1..120}; do
    if curl -s "http://localhost:$BACKEND_PORT" > /dev/null 2>&1; then
        echo -e "${GREEN}✓ 后端已启动${NC}"
        break
    fi
    if [ $i -eq 120 ]; then
        echo -e "${RED}后端启动超时，请检查日志${NC}"
        exit 1
    fi
    sleep 1
done

# 启动前端开发服务器（可选，用于 HMR 热更新）
echo -e "${BLUE}[3/3] 启动前端开发服务器 (端口 $FRONTEND_PORT)...${NC}"
cd "$PROJECT_DIR/vue-code"
npm run dev &
FRONTEND_PID=$!

echo ""
echo -e "${GREEN}╔════════════════════════════════════════════════════════╗${NC}"
echo -e "${GREEN}║          启动完成！                                   ║${NC}"
echo -e "${GREEN}╚════════════════════════════════════════════════════════╝${NC}"
echo ""
echo -e "${BLUE}前端地址:${NC} http://localhost:$FRONTEND_PORT (开发模式，支持 HMR)"
echo -e "${BLUE}后端地址:${NC} http://localhost:$BACKEND_PORT (已构建的最新前端)"
echo ""
echo -e "${YELLOW}按 Ctrl+C 停止所有服务${NC}"

# 捕获退出信号
trap 'echo -e "${YELLOW}停止服务...${NC}"; kill -15 $BACKEND_PID $FRONTEND_PID 2>/dev/null; exit 0' INT TERM

wait
