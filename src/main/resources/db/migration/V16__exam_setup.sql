-- V16: Examination module, Stage 2 - class exam setup and timetable; result date on exam_details.

ALTER TABLE exam_details ADD COLUMN result_date DATE NULL;

CREATE TABLE IF NOT EXISTS exam_class_scheme (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    uuid          BINARY(16)   NOT NULL,
    exam_details_id   BIGINT       NOT NULL,
    grade_id          BIGINT       NOT NULL,
    medium_id         BIGINT       NOT NULL,
    grade_scale_id    BIGINT       NULL,
    division_scale_id BIGINT       NULL,
    pass_percent      DECIMAL(5,2) NOT NULL,
    rank_top_n        INT          NULL,
    card_template     VARCHAR(50)  NULL,
    roll_no_start     INT          NOT NULL,
    roll_no_order     VARCHAR(20)  NOT NULL,
    creation_date DATETIME(6)  NULL,
    last_updated  DATETIME(6)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_exam_class_scheme_uuid (uuid),
    UNIQUE KEY uk_exam_class_scheme (exam_details_id, grade_id, medium_id),
    CONSTRAINT fk_ecs_exam FOREIGN KEY (exam_details_id) REFERENCES exam_details (id),
    CONSTRAINT fk_ecs_grade FOREIGN KEY (grade_id) REFERENCES grade (id),
    CONSTRAINT fk_ecs_medium FOREIGN KEY (medium_id) REFERENCES medium (id),
    CONSTRAINT fk_ecs_gscale FOREIGN KEY (grade_scale_id) REFERENCES grade_scale (id),
    CONSTRAINT fk_ecs_dscale FOREIGN KEY (division_scale_id) REFERENCES grade_scale (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS exam_class_elective_group (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    uuid          BINARY(16)   NOT NULL,
    exam_class_scheme_id BIGINT       NOT NULL,
    group_code           VARCHAR(30)  NOT NULL,
    group_name           VARCHAR(100) NOT NULL,
    choose_count         INT          NOT NULL DEFAULT 1,
    creation_date DATETIME(6)  NULL,
    last_updated  DATETIME(6)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_exam_class_elective_group_uuid (uuid),
    UNIQUE KEY uk_exam_group (exam_class_scheme_id, group_code),
    CONSTRAINT fk_eg_scheme FOREIGN KEY (exam_class_scheme_id) REFERENCES exam_class_scheme (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS exam_class_subject (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    uuid          BINARY(16)   NOT NULL,
    exam_class_scheme_id BIGINT       NOT NULL,
    subject_id           BIGINT       NOT NULL,
    grade_scale_id       BIGINT       NULL,
    elective_group_id    BIGINT       NULL,
    is_optional          BIT(1)       NOT NULL DEFAULT b'0',
    sort_order           INT          NOT NULL DEFAULT 0,
    counts_in_total      BIT(1)       NOT NULL DEFAULT b'1',
    counts_for_result    BIT(1)       NOT NULL DEFAULT b'1',
    pass_marks           DECIMAL(6,2) NULL,
    grade_entry          VARCHAR(12)  NULL,
    creation_date DATETIME(6)  NULL,
    last_updated  DATETIME(6)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_exam_class_subject_uuid (uuid),
    UNIQUE KEY uk_exam_class_subject (exam_class_scheme_id, subject_id),
    CONSTRAINT fk_es_scheme FOREIGN KEY (exam_class_scheme_id) REFERENCES exam_class_scheme (id) ON DELETE CASCADE,
    CONSTRAINT fk_es_subject FOREIGN KEY (subject_id) REFERENCES subject (id),
    CONSTRAINT fk_es_scale FOREIGN KEY (grade_scale_id) REFERENCES grade_scale (id),
    CONSTRAINT fk_es_group FOREIGN KEY (elective_group_id) REFERENCES exam_class_elective_group (id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS exam_class_subject_part (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    uuid          BINARY(16)   NOT NULL,
    exam_class_subject_id BIGINT       NOT NULL,
    exam_part_id          BIGINT       NOT NULL,
    max_marks             DECIMAL(6,2) NOT NULL,
    pass_marks            DECIMAL(6,2) NULL,
    entry_mode            VARCHAR(12)  NOT NULL,
    allow_half_marks      BIT(1)       NOT NULL DEFAULT b'0',
    sort_order            INT          NOT NULL DEFAULT 0,
    creation_date DATETIME(6)  NULL,
    last_updated  DATETIME(6)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_exam_class_subject_part_uuid (uuid),
    UNIQUE KEY uk_exam_subject_part (exam_class_subject_id, exam_part_id),
    CONSTRAINT fk_esp_subject FOREIGN KEY (exam_class_subject_id) REFERENCES exam_class_subject (id) ON DELETE CASCADE,
    CONSTRAINT fk_esp_part FOREIGN KEY (exam_part_id) REFERENCES exam_part (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS exam_subject_component (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    uuid          BINARY(16)   NOT NULL,
    exam_class_subject_part_id BIGINT       NOT NULL,
    label                      VARCHAR(50)  NOT NULL,
    max_marks                  DECIMAL(6,2) NOT NULL,
    sort_order                 INT          NOT NULL DEFAULT 0,
    creation_date DATETIME(6)  NULL,
    last_updated  DATETIME(6)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_exam_subject_component_uuid (uuid),
    CONSTRAINT fk_esc_part FOREIGN KEY (exam_class_subject_part_id) REFERENCES exam_class_subject_part (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS exam_timetable (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    uuid          BINARY(16)   NOT NULL,
    exam_details_id BIGINT       NOT NULL,
    grade_id        BIGINT       NOT NULL,
    medium_id       BIGINT       NOT NULL,
    subject_id      BIGINT       NOT NULL,
    exam_date       DATE         NOT NULL,
    start_time      TIME         NOT NULL,
    end_time        TIME         NOT NULL,
    remarks         VARCHAR(200) NULL,
    creation_date DATETIME(6)  NULL,
    last_updated  DATETIME(6)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_exam_timetable_uuid (uuid),
    UNIQUE KEY uk_exam_timetable (exam_details_id, grade_id, medium_id, subject_id),
    CONSTRAINT fk_et_exam FOREIGN KEY (exam_details_id) REFERENCES exam_details (id),
    CONSTRAINT fk_et_grade FOREIGN KEY (grade_id) REFERENCES grade (id),
    CONSTRAINT fk_et_medium FOREIGN KEY (medium_id) REFERENCES medium (id),
    CONSTRAINT fk_et_subject FOREIGN KEY (subject_id) REFERENCES subject (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
