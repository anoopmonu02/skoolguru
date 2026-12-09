-- Fee dues reminder autopilot (product differentiator #1).
-- fee_dues_reminder_log: one row per student and reminded month; stops duplicates, counts repeats, drives the
--   "all dues clear" thank-you. Plain id columns (no foreign keys), like student_contact_change_log.
-- fee_dues_message: the editable reminder / thank-you texts per school and language. utf8mb4 because the Hindi
--   texts cannot be stored in system_config (latin1).
-- Additive only; no existing table or row is touched. MySQL 5.7 and 8 compatible.
CREATE TABLE IF NOT EXISTS fee_dues_reminder_log (
    id                  BIGINT        NOT NULL AUTO_INCREMENT,
    school_id           BIGINT        NOT NULL,
    academic_year_id    BIGINT        NOT NULL,
    academic_student_id BIGINT        NOT NULL,
    month_master_id     BIGINT        NOT NULL,
    due_date            DATE          NULL,
    reminders_sent      INT           NOT NULL DEFAULT 0,
    last_sent_on        DATE          NULL,
    last_amount         DECIMAL(12,2) NULL,
    thanked_on          DATE          NULL,
    created_on          DATETIME(6)   NULL,
    updated_on          DATETIME(6)   NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_fdrl_student_month (academic_student_id, month_master_id),
    KEY idx_fdrl_school_year (school_id, academic_year_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS fee_dues_message (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    school_id   BIGINT       NOT NULL,
    kind        VARCHAR(20)  NOT NULL,
    lang        VARCHAR(5)   NOT NULL,
    title       VARCHAR(100) NOT NULL,
    body        VARCHAR(500) NOT NULL,
    updated_on  DATETIME(6)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_fdm_school_kind_lang (school_id, kind, lang)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
