#!/bin/bash
set -e

echo "==> 构建 Docker 镜像..."
START=$(date +%s)
# --pull=false 跳过基础镜像拉取；依赖 Docker 层缓存对源码/Maven/npm 增量命中
docker compose build --pull=false
echo "==> 构建用时 $(($(date +%s) - START))s"

echo "==> 重启容器..."
# --quiet-pull 避免每次镜像层面无变化时还打印拉取进度
docker compose up -d --quiet-pull --remove-orphans

echo "==> 等待健康检查..."
# 容器健康检查 start_period=60s + 3 次重试（interval 30s）= 最坏 ~150s
# 这里给 180s 余量即可，原来是 180s 也是这个数
for _ in $(seq 1 36); do
    container_id=$(docker compose ps --quiet xianyu-assistant)
    status=$(docker inspect --format '{{if .State.Health}}{{.State.Health.Status}}{{else}}none{{end}}' "$container_id" 2>/dev/null || true)
    case "$status" in
        healthy)
            echo "==> 服务健康检查通过"
            docker compose ps
            exit 0
            ;;
        unhealthy)
            echo "==> 服务健康检查失败"
            docker compose logs --tail=100 xianyu-assistant
            exit 1
            ;;
    esac
    sleep 5
done

echo "==> 等待健康检查超时"
docker compose logs --tail=100 xianyu-assistant
exit 1
