-- Audit log of money changes (Dec 2026): fee submission, cancellation, balance payment, discounts,
-- fee structure, fines, fee dates, opening balance. The application only ever INSERTs here
-- (AuditLogService); nothing in the app updates or deletes these rows.
CREATE TABLE `audit_log` (
  `id`               bigint       NOT NULL AUTO_INCREMENT,
  `created_at`       datetime(3)  NOT NULL,
  `school_id`        bigint       DEFAULT NULL,
  `academic_year_id` bigint       DEFAULT NULL,
  `user_id`          bigint       DEFAULT NULL,
  `username`         varchar(100) DEFAULT NULL,
  `user_role`        varchar(255) DEFAULT NULL,
  `action`           varchar(60)  NOT NULL,
  `entity_type`      varchar(60)  DEFAULT NULL,
  `entity_id`        bigint       DEFAULT NULL,
  `student_id`       bigint       DEFAULT NULL,
  `old_value`        mediumtext   CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci,
  `new_value`        mediumtext   CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci,
  `reason`           varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `outcome`          varchar(20)  NOT NULL,
  `ip_address`       varchar(64)  DEFAULT NULL,
  `user_agent`       varchar(512) DEFAULT NULL,
  `device_type`      varchar(20)  DEFAULT NULL,
  `session_ref`      varchar(16)  DEFAULT NULL,  -- one-way fingerprint of the login session, never the raw id
  PRIMARY KEY (`id`),
  KEY `idx_audit_school_time` (`school_id`, `created_at`),
  KEY `idx_audit_user_time` (`user_id`, `created_at`),
  KEY `idx_audit_entity` (`entity_type`, `entity_id`),
  KEY `idx_audit_student` (`student_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
