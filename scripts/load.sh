#!/usr/bin/env bash
# G01 HPA 压测脚本
# 用法：./load.sh g01.course.local 120 50
#   $1 主机名（不带 http://）  $2 持续秒数  $3 并发数
set -u
HOST="${1:-g01.course.local}"
DURATION="${2:-120}"
CONCURRENCY="${3:-50}"

echo "=== 压测开始 $(date '+%Y-%m-%d %H:%M:%S') ==="
echo "目标: http://${HOST}/api/activities  时长: ${DURATION}s  并发: ${CONCURRENCY}"

for i in $(seq 1 "${CONCURRENCY}"); do
  (
    end=$((SECONDS + DURATION))
    while [ $SECONDS -lt $end ]; do
      curl -s "http://${HOST}/api/activities?pageNum=1&pageSize=50" >/dev/null
    done
  ) &
done

wait
echo "=== 压测结束 $(date '+%Y-%m-%d %H:%M:%S') ==="
echo "观察：kubectl -n enterprise-g01 get pods -w ; kubectl -n enterprise-g01 get hpa"
