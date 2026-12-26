-- ============================================================================
-- V14: Examination module, Stage 1 master tables.
--   subject, exam_part           - shared by all branches
--   grade_scale(_band), exam_wing(_grade), print_header, exam_print_text
--                                - one set per branch (school_id)
--   examination                  - gains local_name and exam_type
-- All text is utf8mb4 so local-language (Hindi) names can be stored.
-- ============================================================================

CREATE TABLE IF NOT EXISTS subject (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    uuid          BINARY(16)   NOT NULL,
    subject_name  VARCHAR(100) NOT NULL,
    short_name    VARCHAR(20)  NULL,
    local_name    VARCHAR(100) NULL,
    result_type   VARCHAR(10)  NOT NULL,
    sort_order    INT          NOT NULL DEFAULT 0,
    active        BIT(1)       NOT NULL DEFAULT b'1',
    creation_date DATETIME(6)  NULL,
    last_updated  DATETIME(6)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_subject_uuid (uuid),
    UNIQUE KEY uk_subject_name (subject_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS exam_part (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    uuid          BINARY(16)   NOT NULL,
    part_name     VARCHAR(50)  NOT NULL,
    local_name    VARCHAR(100) NULL,
    short_label   VARCHAR(20)  NULL,
    sort_order    INT          NOT NULL DEFAULT 0,
    active        BIT(1)       NOT NULL DEFAULT b'1',
    creation_date DATETIME(6)  NULL,
    last_updated  DATETIME(6)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_exam_part_uuid (uuid),
    UNIQUE KEY uk_exam_part_name (part_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO exam_part (uuid, part_name, short_label, sort_order, creation_date, last_updated) VALUES
    (UUID_TO_BIN(UUID()), 'Theory',    'THEORY',     1, NOW(6), NOW(6)),
    (UUID_TO_BIN(UUID()), 'Practical', 'PRACTICAL',  2, NOW(6), NOW(6)),
    (UUID_TO_BIN(UUID()), 'Oral',      'ORAL',       3, NOW(6), NOW(6)),
    (UUID_TO_BIN(UUID()), 'Paper I',   'Ist PAPER',  4, NOW(6), NOW(6)),
    (UUID_TO_BIN(UUID()), 'Paper II',  'IInd PAPER', 5, NOW(6), NOW(6)),
    (UUID_TO_BIN(UUID()), 'Activity',  'ACTIVITY',   6, NOW(6), NOW(6));

CREATE TABLE IF NOT EXISTS grade_scale (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    uuid          BINARY(16)   NOT NULL,
    school_id     BIGINT       NOT NULL,
    scale_name    VARCHAR(100) NOT NULL,
    scale_type    VARCHAR(10)  NOT NULL,
    active        BIT(1)       NOT NULL DEFAULT b'1',
    creation_date DATETIME(6)  NULL,
    last_updated  DATETIME(6)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_grade_scale_uuid (uuid),
    UNIQUE KEY uk_grade_scale_name (school_id, scale_name),
    CONSTRAINT fk_grade_scale_school FOREIGN KEY (school_id) REFERENCES school (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS grade_scale_band (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    uuid           BINARY(16)   NOT NULL,
    grade_scale_id BIGINT       NOT NULL,
    grade_label    VARCHAR(20)  NOT NULL,
    local_label    VARCHAR(50)  NULL,
    min_percent    DECIMAL(5,2) NOT NULL,
    max_percent    DECIMAL(5,2) NOT NULL,
    remark         VARCHAR(100) NULL,
    sort_order     INT          NOT NULL DEFAULT 0,
    creation_date  DATETIME(6)  NULL,
    last_updated   DATETIME(6)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_grade_scale_band_uuid (uuid),
    CONSTRAINT fk_grade_scale_band_scale FOREIGN KEY (grade_scale_id) REFERENCES grade_scale (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS exam_wing (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    uuid          BINARY(16)   NOT NULL,
    school_id     BIGINT       NOT NULL,
    wing_name     VARCHAR(100) NOT NULL,
    local_name    VARCHAR(100) NULL,
    sort_order    INT          NOT NULL DEFAULT 0,
    roll_no_order VARCHAR(20)  NOT NULL DEFAULT 'SECTION_SR_NO',
    active        BIT(1)       NOT NULL DEFAULT b'1',
    creation_date DATETIME(6)  NULL,
    last_updated  DATETIME(6)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_exam_wing_uuid (uuid),
    UNIQUE KEY uk_exam_wing_name (school_id, wing_name),
    CONSTRAINT fk_exam_wing_school FOREIGN KEY (school_id) REFERENCES school (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS exam_wing_grade (
    id            BIGINT      NOT NULL AUTO_INCREMENT,
    uuid          BINARY(16)  NOT NULL,
    exam_wing_id  BIGINT      NOT NULL,
    school_id     BIGINT      NOT NULL,
    grade_id      BIGINT      NOT NULL,
    creation_date DATETIME(6) NULL,
    last_updated  DATETIME(6) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_exam_wing_grade_uuid (uuid),
    UNIQUE KEY uk_exam_wing_grade_class (school_id, grade_id),
    CONSTRAINT fk_exam_wing_grade_wing FOREIGN KEY (exam_wing_id) REFERENCES exam_wing (id),
    CONSTRAINT fk_exam_wing_grade_school FOREIGN KEY (school_id) REFERENCES school (id),
    CONSTRAINT fk_exam_wing_grade_grade FOREIGN KEY (grade_id) REFERENCES grade (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Report header, one row per branch. Blank fields fall back to the school record.
CREATE TABLE IF NOT EXISTS print_header (
    id                     BIGINT       NOT NULL AUTO_INCREMENT,
    uuid                   BINARY(16)   NOT NULL,
    school_id              BIGINT       NOT NULL,
    institution_name       VARCHAR(200) NULL,
    institution_name_local VARCHAR(200) NULL,
    sub_line               VARCHAR(200) NULL,
    sub_line_local         VARCHAR(200) NULL,
    address                VARCHAR(500) NULL,
    address_local          VARCHAR(500) NULL,
    phone                  VARCHAR(100) NULL,
    email                  VARCHAR(100) NULL,
    website                VARCHAR(100) NULL,
    logo_file              VARCHAR(255) NULL,
    creation_date          DATETIME(6)  NULL,
    last_updated           DATETIME(6)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_print_header_uuid (uuid),
    UNIQUE KEY uk_print_header_school (school_id),
    CONSTRAINT fk_print_header_school FOREIGN KEY (school_id) REFERENCES school (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Printed notes. exam_details_id NULL = the default text for the branch.
CREATE TABLE IF NOT EXISTS exam_print_text (
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    uuid            BINARY(16)  NOT NULL,
    school_id       BIGINT      NOT NULL,
    text_type       VARCHAR(30) NOT NULL,
    exam_details_id BIGINT      NULL,
    body            TEXT        NOT NULL,
    creation_date   DATETIME(6) NULL,
    last_updated    DATETIME(6) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_exam_print_text_uuid (uuid),
    UNIQUE KEY uk_exam_print_text (school_id, text_type, exam_details_id),
    CONSTRAINT fk_exam_print_text_school FOREIGN KEY (school_id) REFERENCES school (id),
    CONSTRAINT fk_exam_print_text_exam FOREIGN KEY (exam_details_id) REFERENCES exam_details (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Each column is converted by name so that remarks stays TEXT.
ALTER TABLE examination
    MODIFY examination_name VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL,
    MODIFY remarks TEXT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci,
    ADD COLUMN local_name VARCHAR(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL,
    ADD COLUMN exam_type VARCHAR(20) NULL,
    DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
