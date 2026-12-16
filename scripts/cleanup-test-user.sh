#!/usr/bin/env bash
# 清理端到端测试创建的临时账号（只删"测试前缀 + 纯数字后缀"的账号，不动种子数据与他人账号）
#
# 用法：
#   DB_HOST=127.0.0.1 DB_PORT=3306 DB_USER=root DB_PASSWORD=xxx ./scripts/cleanup-test-user.sh
#
# 覆盖的测试前缀：
#   reg   ui-register-test.mjs 注册的学生
#   itest api-smoke-test.mjs 注册的学生
#   rev   / rev2  接口测试注册的审核员
#   trev  三角色 E2E 注册的审核员
#   adm   接口测试创建的管理员
#   tadm  三角色 E2E 创建的管理员
#   pw    ui-forgot-test.mjs 注册的改密测试账号
#
# 注意：`adm` 前缀若不加数字后缀限制会误匹配 admin01，因此这里用正则限定"前缀 + 6~7 位纯数字"。

set -u

DB_HOST="${DB_HOST:-127.0.0.1}"
DB_PORT="${DB_PORT:-3306}"
DB_NAME="${DB_NAME:-ctts_g01}"
DB_USER="${DB_USER:-root}"
DB_PASSWORD="${DB_PASSWORD:-}"

PATTERN="^(reg|itest|trev|tadm|rev2?|adm|pw)[0-9]{6,7}\$"

echo "=== 待清理账号 ==="
mysql -h"${DB_HOST}" -P"${DB_PORT}" -u"${DB_USER}" -p"${DB_PASSWORD}" "${DB_NAME}" \
  -e "SELECT id, username, role, status FROM sys_user WHERE username REGEXP '${PATTERN}';"

mysql -h"${DB_HOST}" -P"${DB_PORT}" -u"${DB_USER}" -p"${DB_PASSWORD}" "${DB_NAME}" \
  -e "DELETE FROM sys_user WHERE username REGEXP '${PATTERN}';"

echo "=== 清理后 ==="
mysql -h"${DB_HOST}" -P"${DB_PORT}" -u"${DB_USER}" -p"${DB_PASSWORD}" "${DB_NAME}" \
  -e "SELECT COUNT(*) AS users, SUM(role='ADMIN') AS admins, SUM(role='REVIEWER') AS reviewers, SUM(role='STUDENT') AS students FROM sys_user;"

echo "提示：布隆过滤器中仍会残留这些用户名（布隆过滤器不支持删除），只影响少量位图空间，不影响正确性。"
