#!/usr/bin/env bash
# 备份 / 还原 ctts_g01 的 8 张表
#
# 用法：
#   DB_PASSWORD=xxx ./scripts/backup-db.sh backup   [文件路径]
#   DB_PASSWORD=xxx ./scripts/backup-db.sh restore  <文件路径>
#
# 注意：备份必须包含全部 8 张表（尤其是 activity_item）。
# 只还原 activity 而漏掉 activity_item，会让旧明细"挂"到 id 被复用的新活动上，
# 表现为「明细合计 ≠ 申请金额」，这个坑在本项目里真实踩过一次。

set -eu

ACTION="${1:-backup}"
FILE="${2:-}"
DB_HOST="${DB_HOST:-127.0.0.1}"
DB_PORT="${DB_PORT:-3306}"
DB_NAME="${DB_NAME:-ctts_g01}"
DB_USER="${DB_USER:-root}"
DB_PASSWORD="${DB_PASSWORD:-}"

TABLES=(club sys_user sys_dict activity activity_item settlement approval_record status_log)

if [ "${ACTION}" = "backup" ]; then
  FILE="${FILE:-g01-backup-$(date +%Y%m%d-%H%M%S).sql}"
  mysqldump -h"${DB_HOST}" -P"${DB_PORT}" -u"${DB_USER}" -p"${DB_PASSWORD}" \
    --default-character-set=utf8mb4 --skip-add-locks --skip-comments \
    "${DB_NAME}" "${TABLES[@]}" > "${FILE}"
  echo "已备份 ${#TABLES[@]} 张表 -> ${FILE}"
elif [ "${ACTION}" = "restore" ]; then
  if [ -z "${FILE}" ]; then
    echo "用法：$0 restore <备份文件>"; exit 1
  fi
  mysql -h"${DB_HOST}" -P"${DB_PORT}" -u"${DB_USER}" -p"${DB_PASSWORD}" \
    --default-character-set=utf8mb4 "${DB_NAME}" < "${FILE}"
  echo "已还原 -> ${FILE}"
  echo "建议随后执行一致性检查：明细合计 = 申请金额、无孤儿明细"
else
  echo "未知动作：${ACTION}（只支持 backup / restore）"; exit 1
fi
