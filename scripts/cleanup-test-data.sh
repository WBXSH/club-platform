#!/usr/bin/env bash
# 清理端到端测试在业务表里造的数据（活动 / 明细 / 结项 / 审批记录 / 日志）
#
# 用法：DB_PASSWORD=xxx ./scripts/cleanup-test-data.sh
#
# 说明：
#   api-smoke-test.mjs 会创建「自动化测试-*」活动并走完审批/结项流程，
#   ui 系列脚本只读，但注册类脚本会建账号（用 cleanup-test-user.sh 清）。
#   本脚本只删测试单据，不动种子数据与他人手工创建的单据。
#
# 删除顺序很重要：settlement 外键指向 activity 且没有级联，
# 必须先删结项单，再删活动（activity_item 有 ON DELETE CASCADE，会自动跟着删）。

set -eu

DB_HOST="${DB_HOST:-127.0.0.1}"
DB_PORT="${DB_PORT:-3306}"
DB_NAME="${DB_NAME:-ctts_g01}"
DB_USER="${DB_USER:-root}"
DB_PASSWORD="${DB_PASSWORD:-}"

MYSQL="mysql -h${DB_HOST} -P${DB_PORT} -u${DB_USER} -p${DB_PASSWORD} --default-character-set=utf8mb4 ${DB_NAME}"

echo "=== 清理前 ==="
${MYSQL} -e "SELECT COUNT(*) AS activities FROM activity; SELECT COUNT(*) AS settlements FROM settlement;"

${MYSQL} -e "
DELETE s FROM settlement s JOIN activity a ON a.id = s.activity_id
 WHERE a.title LIKE '自动化测试-%' OR a.title LIKE '调试%';
DELETE FROM activity WHERE title LIKE '自动化测试-%' OR title LIKE '调试%';
DELETE i FROM activity_item i LEFT JOIN activity a ON a.id = i.activity_id WHERE a.id IS NULL;
DELETE r FROM approval_record r LEFT JOIN activity a ON a.id = r.activity_id WHERE a.id IS NULL;
DELETE l FROM status_log l WHERE l.biz_type = 'ACTIVITY'
  AND NOT EXISTS (SELECT 1 FROM activity a WHERE a.id = l.biz_id);
-- 删除已结项的测试活动后，budget_used 不会自动回退（它不是外键/触发器维护的），
-- 这里按「已结项实际支出 + 在途批准额」重算，避免预算账实不符。
UPDATE club c
LEFT JOIN (
  SELECT club_id,
         SUM(CASE WHEN status = 'SETTLED' THEN actual_amount
                  WHEN status IN ('APPROVED', 'IN_PROGRESS', 'PENDING_SETTLEMENT') THEN approved_amount
                  ELSE 0 END) AS used
  FROM activity WHERE deleted = 0 GROUP BY club_id
) x ON x.club_id = c.id
SET c.budget_used = IFNULL(x.used, 0);
"

echo "=== 清理后 ==="
${MYSQL} -e "
SELECT COUNT(*) AS activities, (SELECT COUNT(*) FROM activity_item) AS items,
       (SELECT COUNT(*) FROM settlement) AS settlements FROM activity;
SELECT COUNT(*) AS sum_mismatch FROM (
  SELECT a.id FROM activity a LEFT JOIN activity_item i ON i.activity_id = a.id
   GROUP BY a.id, a.apply_amount HAVING IFNULL(SUM(i.amount),0) <> a.apply_amount) t;
"
