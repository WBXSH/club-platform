-- =====================================================================
-- G01 社团活动与经费申请平台 · 建库建表脚本
-- 目标库：ctts_g01   字符集：utf8mb4   时区：Asia/Shanghai
-- 执行方式：mysql -uroot -p < database/schema.sql
-- 表数量：8 张（sys_user / club / sys_dict / activity / activity_item
--               settlement / approval_record / status_log）
-- =====================================================================

CREATE DATABASE IF NOT EXISTS `ctts_g01`
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;

USE `ctts_g01`;

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS `status_log`;
DROP TABLE IF EXISTS `approval_record`;
DROP TABLE IF EXISTS `settlement`;
DROP TABLE IF EXISTS `activity_item`;
DROP TABLE IF EXISTS `activity`;
DROP TABLE IF EXISTS `sys_dict`;
DROP TABLE IF EXISTS `sys_user`;
DROP TABLE IF EXISTS `club`;

SET FOREIGN_KEY_CHECKS = 1;

-- ---------------------------------------------------------------------
-- 1. club 主数据表：社团档案与预算额度
-- ---------------------------------------------------------------------
CREATE TABLE `club` (
  `id`             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `name`           VARCHAR(50)  NOT NULL COMMENT '社团名称',
  `category`       VARCHAR(20)  NOT NULL COMMENT '学术/文艺/体育/公益/实践',
  `leader_user_id` BIGINT       DEFAULT NULL COMMENT '社长（sys_user.id）',
  `advisor_user_id` BIGINT      DEFAULT NULL COMMENT '指导老师（sys_user.id）',
  `budget_total`   DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '年度预算',
  `budget_used`    DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '已占用/已使用',
  `description`    VARCHAR(500) DEFAULT NULL COMMENT '社团简介',
  `status`         TINYINT      NOT NULL DEFAULT 1 COMMENT '1 启用 / 0 停用',
  `created_at`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_name` (`name`),
  KEY `idx_status` (`status`),
  KEY `idx_category` (`category`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '社团主数据表';

-- ---------------------------------------------------------------------
-- 2. sys_user 用户表：账号、角色、BCrypt 密码
-- ---------------------------------------------------------------------
CREATE TABLE `sys_user` (
  `id`         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `username`   VARCHAR(50)  NOT NULL COMMENT '登录名',
  `password`   VARCHAR(100) NOT NULL COMMENT 'BCrypt 密文（禁止明文/可逆加密）',
  `real_name`  VARCHAR(50)  NOT NULL COMMENT '姓名',
  `student_no` VARCHAR(20)  DEFAULT NULL COMMENT '学号，老师/管理员为空',
  `role`       VARCHAR(20)  NOT NULL COMMENT 'STUDENT / REVIEWER / ADMIN',
  `club_id`    BIGINT       DEFAULT NULL COMMENT '所属/指导社团',
  `phone`      VARCHAR(20)  DEFAULT NULL COMMENT '手机号',
  `email`      VARCHAR(100) DEFAULT NULL COMMENT '邮箱',
  `status`     TINYINT      NOT NULL DEFAULT 1 COMMENT '0 禁用 / 1 启用 / 2 待审核（审核员注册后待管理员审批）',
  `deleted`    TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  `created_at` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_username` (`username`),
  UNIQUE KEY `uk_student_no` (`student_no`),
  KEY `idx_role` (`role`),
  KEY `idx_club` (`club_id`),
  CONSTRAINT `fk_user_club` FOREIGN KEY (`club_id`) REFERENCES `club` (`id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '用户表';

-- club 与 sys_user 互相引用，采用建表后补外键的方式，避免循环依赖
ALTER TABLE `club`
  ADD CONSTRAINT `fk_club_leader` FOREIGN KEY (`leader_user_id`) REFERENCES `sys_user` (`id`),
  ADD CONSTRAINT `fk_club_advisor` FOREIGN KEY (`advisor_user_id`) REFERENCES `sys_user` (`id`);

-- ---------------------------------------------------------------------
-- 3. sys_dict 主数据表：活动类别、驳回原因、经费科目等字典
-- ---------------------------------------------------------------------
CREATE TABLE `sys_dict` (
  `id`         BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
  `dict_type`  VARCHAR(32) NOT NULL COMMENT '字典类型：ACTIVITY_CATEGORY/REJECT_REASON/FUND_SUBJECT',
  `dict_code`  VARCHAR(32) NOT NULL COMMENT '字典编码',
  `dict_label` VARCHAR(50) NOT NULL COMMENT '字典标签',
  `sort_no`    INT         NOT NULL DEFAULT 0 COMMENT '排序号',
  `status`     TINYINT     NOT NULL DEFAULT 1 COMMENT '1 启用 / 0 停用',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_type_code` (`dict_type`, `dict_code`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '数据字典表';

-- ---------------------------------------------------------------------
-- 4. activity 业务单据表：活动申请主单（核心）
-- ---------------------------------------------------------------------
CREATE TABLE `activity` (
  `id`                   BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  `activity_no`          VARCHAR(32)   NOT NULL COMMENT '业务单号 ACT+yyyyMMdd+4位序号',
  `club_id`              BIGINT        NOT NULL COMMENT '所属社团',
  `applicant_id`         BIGINT        NOT NULL COMMENT '申请人（防越权依据）',
  `title`                VARCHAR(100)  NOT NULL COMMENT '活动名称',
  `category`             VARCHAR(20)   NOT NULL COMMENT '活动类别（取自字典）',
  `location`             VARCHAR(100)  NOT NULL COMMENT '活动地点',
  `start_time`           DATETIME      NOT NULL COMMENT '开始时间',
  `end_time`             DATETIME      NOT NULL COMMENT '结束时间',
  `expected_participants` INT          NOT NULL DEFAULT 0 COMMENT '预计参与人数',
  `description`          TEXT          DEFAULT NULL COMMENT '活动方案',
  `apply_amount`         DECIMAL(10,2) NOT NULL COMMENT '申请金额 > 0',
  `approved_amount`      DECIMAL(10,2) DEFAULT NULL COMMENT '批准金额',
  `actual_amount`        DECIMAL(10,2) DEFAULT NULL COMMENT '实际支出 <= 批准金额',
  `status`               VARCHAR(24)   NOT NULL COMMENT '见状态机 DRAFT..CANCELLED',
  `current_handler_id`   BIGINT        DEFAULT NULL COMMENT '当前待办人',
  `version`              INT           NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
  `deleted`              TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  `created_at`           DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`           DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_activity_no` (`activity_no`),
  KEY `idx_club_status` (`club_id`, `status`),
  KEY `idx_applicant` (`applicant_id`),
  KEY `idx_status_created` (`status`, `created_at`),
  KEY `idx_start_time` (`start_time`),
  KEY `idx_handler` (`current_handler_id`),
  CONSTRAINT `fk_activity_club` FOREIGN KEY (`club_id`) REFERENCES `club` (`id`),
  CONSTRAINT `fk_activity_applicant` FOREIGN KEY (`applicant_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `fk_activity_handler` FOREIGN KEY (`current_handler_id`) REFERENCES `sys_user` (`id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '活动申请主单';

-- ---------------------------------------------------------------------
-- 5. activity_item 业务单据子表：活动经费明细
-- ---------------------------------------------------------------------
CREATE TABLE `activity_item` (
  `id`          BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  `activity_id` BIGINT        NOT NULL COMMENT '所属活动',
  `item_name`   VARCHAR(50)   NOT NULL COMMENT '明细名称',
  `item_type`   VARCHAR(20)   NOT NULL COMMENT '经费科目（取字典 FUND_SUBJECT）',
  `amount`      DECIMAL(10,2) NOT NULL COMMENT '明细金额',
  `remark`      VARCHAR(200)  DEFAULT NULL COMMENT '备注',
  PRIMARY KEY (`id`),
  KEY `idx_activity_id` (`activity_id`),
  CONSTRAINT `fk_item_activity` FOREIGN KEY (`activity_id`) REFERENCES `activity` (`id`) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '活动经费明细';

-- ---------------------------------------------------------------------
-- 6. settlement 业务单据表：结项报销单
-- ---------------------------------------------------------------------
CREATE TABLE `settlement` (
  `id`              BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  `settlement_no`   VARCHAR(32)   NOT NULL COMMENT '结项单号 STL+yyyyMMdd+4位序号',
  `activity_id`     BIGINT        NOT NULL COMMENT '关联活动（唯一，防重复结项）',
  `applicant_id`    BIGINT        NOT NULL COMMENT '申请人',
  `actual_amount`   DECIMAL(10,2) NOT NULL COMMENT '实际支出',
  `invoice_count`   INT           NOT NULL DEFAULT 0 COMMENT '票据张数',
  `summary`         TEXT          DEFAULT NULL COMMENT '结项总结',
  `attachment_urls` VARCHAR(1000) DEFAULT NULL COMMENT '票据附件地址，逗号分隔',
  `status`          VARCHAR(16)   NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / PASS / REJECT',
  `auditor_id`      BIGINT        DEFAULT NULL COMMENT '审批人',
  `audit_comment`   VARCHAR(500)  DEFAULT NULL COMMENT '审批意见',
  `submitted_at`    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '提交时间',
  `audited_at`      DATETIME      DEFAULT NULL COMMENT '审批时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_settlement_no` (`settlement_no`),
  UNIQUE KEY `uk_activity_id` (`activity_id`),
  KEY `idx_status` (`status`),
  KEY `idx_applicant` (`applicant_id`),
  KEY `idx_submitted_at` (`submitted_at`),
  CONSTRAINT `fk_settlement_activity` FOREIGN KEY (`activity_id`) REFERENCES `activity` (`id`),
  CONSTRAINT `fk_settlement_applicant` FOREIGN KEY (`applicant_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `fk_settlement_auditor` FOREIGN KEY (`auditor_id`) REFERENCES `sys_user` (`id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '结项报销单';

-- ---------------------------------------------------------------------
-- 7. approval_record 处理记录表：每次审核/审批的处理意见
-- ---------------------------------------------------------------------
CREATE TABLE `approval_record` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `activity_id` BIGINT       NOT NULL COMMENT '关联活动',
  `step`        VARCHAR(16)  NOT NULL COMMENT 'REVIEW / FUND / SETTLE',
  `handler_id`  BIGINT       NOT NULL COMMENT '处理人',
  `action`      VARCHAR(16)  NOT NULL COMMENT 'APPROVE / REJECT',
  `from_status` VARCHAR(24)  NOT NULL COMMENT '处理前状态',
  `to_status`   VARCHAR(24)  NOT NULL COMMENT '处理后状态',
  `comment`     VARCHAR(500) DEFAULT NULL COMMENT '处理意见',
  `created_at`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_activity_step` (`activity_id`, `step`),
  KEY `idx_handler` (`handler_id`),
  KEY `idx_created_at` (`created_at`),
  CONSTRAINT `fk_record_activity` FOREIGN KEY (`activity_id`) REFERENCES `activity` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_record_handler` FOREIGN KEY (`handler_id`) REFERENCES `sys_user` (`id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '审批处理记录';

-- ---------------------------------------------------------------------
-- 8. status_log 状态变更日志表：全量状态流转留痕
-- ---------------------------------------------------------------------
CREATE TABLE `status_log` (
  `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `biz_type`      VARCHAR(16)  NOT NULL COMMENT 'ACTIVITY / SETTLEMENT',
  `biz_id`        BIGINT       NOT NULL COMMENT '业务主键',
  `from_status`   VARCHAR(24)  DEFAULT NULL COMMENT '原状态',
  `to_status`     VARCHAR(24)  NOT NULL COMMENT '新状态',
  `operator_id`   BIGINT       DEFAULT NULL COMMENT '操作人 ID',
  `operator_name` VARCHAR(50)  DEFAULT NULL COMMENT '操作人姓名（冗余留痕）',
  `remark`        VARCHAR(500) DEFAULT NULL COMMENT '备注',
  `created_at`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_biz` (`biz_type`, `biz_id`),
  KEY `idx_created_at` (`created_at`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '状态变更日志';
