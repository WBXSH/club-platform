# 数据库设计

## 1. ER 关系

```
sys_user 1 ──< activity (applicant_id)      一个用户可提交多张活动单
club     1 ──< activity (club_id)           一个社团拥有多张活动单
club     1 ──< sys_user (club_id)           社团成员（学生/主属审核员）
activity 1 ──< activity_item                经费明细，1 : N
activity 1 ──1 settlement                   结项单，唯一索引保证 1 : 1
activity 1 ──< approval_record              每次审核/审批的处理记录
(activity|settlement) 1 ──< status_log       全量状态留痕（biz_type + biz_id 逻辑关联）
```

外键：`activity.club_id / applicant_id / current_handler_id`、`activity_item.activity_id`、
`settlement.activity_id / applicant_id / auditor_id`、`approval_record.activity_id / handler_id`、
`sys_user.club_id`、`club.leader_user_id / advisor_user_id`。

> `club` 与 `sys_user` 互相引用，`schema.sql` 采用「先建表再补外键」避免循环依赖。

## 2. 表清单（8 张）

| # | 表 | 说明 | 种子行数 |
|---|---|---|---|
| 1 | `sys_user` | 用户（BCrypt 密码、三角色） | 12 |
| 2 | `club` | 社团档案与预算额度 | 6 |
| 3 | `sys_dict` | 活动类别 / 驳回原因 / 经费科目 | 12 |
| 4 | `activity` | 活动申请主单（核心） | 23 |
| 5 | `activity_item` | 经费明细 | 60 |
| 6 | `settlement` | 结项报销单 | 11 |
| 7 | `approval_record` | 处理意见 | 47 |
| 8 | `status_log` | 状态变更日志 | 127 |

字段定义见 `database/schema.sql`，与任务书 §5.2 一一对应，未新增字段。

- 字符集 `utf8mb4` / 排序 `utf8mb4_unicode_ci`，存储引擎 InnoDB
- 时间统一 `DATETIME`，金额统一 `DECIMAL(10,2)`，**无 FLOAT**
- 逻辑删除：`activity.deleted`、`sys_user.deleted`（MyBatis-Plus `@TableLogic`）

## 3. 索引设计

| 表 | 索引 | 用途 |
|---|---|---|
| `sys_user` | `uk_username`、`uk_student_no`、`idx_role`、`idx_club` | 登录唯一、按角色筛选、按社团归属 |
| `club` | `uk_name`、`idx_status`、`idx_category` | 名称唯一、启停筛选 |
| `activity` | `uk_activity_no`、`idx_club_status(club_id,status)`、`idx_applicant`、`idx_status_created(status,created_at)`、`idx_start_time`、`idx_handler` | 列表多条件分页、待办查询、趋势统计、当前待办人 |
| `activity_item` | `idx_activity_id` | 明细批量取，避免 N+1 |
| `settlement` | `uk_settlement_no`、`uk_activity_id`、`idx_status`、`idx_applicant`、`idx_submitted_at` | **唯一索引兜底防重复结项** |
| `approval_record` | `idx_activity_step(activity_id,step)`、`idx_handler`、`idx_created_at` | 详情时间线、通过率与审批时长统计 |
| `status_log` | `idx_biz(biz_type,biz_id)`、`idx_created_at` | 审计追溯 |
| `sys_dict` | `uk_type_code(dict_type,dict_code)` | 字典唯一 |

## 4. 并发与事务方案

| 场景 | 风险 | 方案 | 原理 |
|---|---|---|---|
| 经费审批（写活动 + 扣预算 + 写日志 + 写记录） | 部分成功导致账实不符 | `@Transactional` 单事务；预算条件更新影响行数为 0 时抛 `42200`，活动状态随之回滚到 `PENDING_FUND` | 任一写失败整体回滚 |
| 同社团并发申请导致超额 | 先查后扣，超卖 | `UPDATE club SET budget_used = budget_used + #{amt} WHERE id = #{id} AND budget_total - budget_used >= #{amt}` | WHERE 条件在 InnoDB 行锁内原子判定，避免 TOCTOU |
| 重复提交 / 并发状态流转 | 一单两次审批 | `version` 乐观锁 + 状态前置条件：`UPDATE ... SET status=?, version=version+1 WHERE id=? AND status=? AND version=?` | 影响行数 0 → `40901` |
| 重复结项 | 一活动两条结项单 | `settlement.activity_id` 唯一索引 | 唯一约束兜底，插入冲突转业务异常 |
| 结项审批通过 | 活动与结项双表更新 | 单事务 + 活动状态条件更新，再按「批准金额 - 实际支出」差额释放预算 | 保证活动、结项单、社团预算三者一致 |

**回滚验证方式**：审批时把 `approvedAmount` 设为大于剩余预算的值，后端返回 `42200`
且数据库中 `activity.status` 仍为 `PENDING_FUND`、`club.budget_used` 未变（见 `docs/business-flow-record.md`）。

## 5. 关键 SQL 片段

多条件分页 + 联表 VO（`ActivityMapper.xml`）：

```xml
SELECT a.id, a.activity_no, a.title, c.name AS club_name, u.real_name AS applicant_name, ...
FROM activity a
JOIN club c ON c.id = a.club_id
JOIN sys_user u ON u.id = a.applicant_id
LEFT JOIN sys_user h ON h.id = a.current_handler_id
WHERE a.deleted = 0
  <!-- 数据范围：STUDENT 仅本人 / REVIEWER 所指导社团 / ADMIN 全平台 -->
ORDER BY a.created_at DESC, a.id DESC
```

预算占用（原子）：

```sql
UPDATE club SET budget_used = budget_used + #{amount}
WHERE id = #{clubId} AND budget_total - budget_used >= #{amount};
```

统计聚合（一次查询完成，无 N+1）：

```sql
SELECT COUNT(*) AS activityTotal,
       IFNULL(SUM(CASE WHEN a.status='SETTLED' THEN 1 ELSE 0 END),0) AS settledCount,
       IFNULL(SUM(CASE WHEN a.status='SETTLED' THEN a.actual_amount ELSE 0 END),0) AS totalActual,
       IFNULL(SUM(CASE WHEN a.status IN ('APPROVED','IN_PROGRESS','PENDING_SETTLEMENT')
                       THEN a.approved_amount ELSE 0 END),0) AS budgetOccupied
FROM activity a JOIN club c ON c.id = a.club_id
WHERE a.deleted = 0 ...
```

## 6. 种子数据的一致性约束

`seed.sql` 写入后通过 SQL 断言校验（见 `evidence/01-db/`）：

1. 每条 `activity_item.amount` 合计 == `activity.apply_amount`（0 条不符）
2. `approved_amount <= apply_amount`、`actual_amount <= approved_amount`
3. `end_time > start_time`
4. `club.budget_used` == 该社团已结项 `actual_amount` + 在途 `approved_amount`（6/6 一致）
5. 23 条活动覆盖全部 10 个状态
6. 边界值：辩论社剩余预算 5200.00 == 活动 23 的申请金额 5200.00
