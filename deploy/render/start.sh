#!/usr/bin/env bash
# Render 容器入口：按 $PORT 渲染 nginx 配置，启动 Spring Boot，等待就绪后启动 nginx。
set -euo pipefail

PUBLIC_PORT="${PORT:-10000}"
BACKEND_PORT="${SERVER_PORT:-8080}"
export SERVER_PORT="$BACKEND_PORT"

echo "[start] public_port=${PUBLIC_PORT} backend_port=${BACKEND_PORT} profile=${SPRING_PROFILES_ACTIVE:-unset}"
echo "[start] java_opts=${JAVA_OPTS:-}"

sed "s/__PUBLIC_PORT__/${PUBLIC_PORT}/g" /app/nginx.conf.template > /etc/nginx/conf.d/default.conf

JAVA_BIN="java"
if [ -n "${JAVA_HOME:-}" ] && [ -x "${JAVA_HOME}/bin/java" ]; then
  JAVA_BIN="${JAVA_HOME}/bin/java"
fi

# shellcheck disable=SC2086
"$JAVA_BIN" ${JAVA_OPTS:-} -jar /app/poi-system.jar &
JAVA_PID=$!

echo "[start] waiting for backend /api/health ..."
READY=0
for i in $(seq 1 180); do
  if curl -fsS "http://127.0.0.1:${BACKEND_PORT}/api/health" >/dev/null 2>&1; then
    echo "[start] backend ready after ${i}s"
    READY=1
    break
  fi
  if ! kill -0 "$JAVA_PID" 2>/dev/null; then
    echo "[start] backend exited before becoming ready" >&2
    wait "$JAVA_PID" || true
    exit 1
  fi
  sleep 1
done
if [ "$READY" != "1" ]; then
  echo "[start] backend did not become ready within 180s, starting nginx anyway" >&2
fi

nginx -g 'daemon off;' &
NGINX_PID=$!

cleanup() {
  kill -TERM "$NGINX_PID" "$JAVA_PID" 2>/dev/null || true
  wait "$NGINX_PID" 2>/dev/null || true
  wait "$JAVA_PID" 2>/dev/null || true
}
trap cleanup TERM INT

wait -n "$JAVA_PID" "$NGINX_PID" || true
cleanup
