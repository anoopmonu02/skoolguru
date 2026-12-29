-- Examination module, Part 2 stage 1: marks entry.

-- One row per subject of a grade setup and section: its lock state and a version for concurrent edits.
CREATE TABLE exam_mark_sheet (
    id                    BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    uuid                  BINARY(16)   NOT NULL UNIQUE,
    exam_class_subject_id BIGINT       NOT NULL,
    section_id            BIGINT       NOT NULL,
    status                VARCHAR(10)  NOT NULL,
    submitted_by          VARCHAR(100) NULL,
    submitted_at          DATETIME(6)  NULL,
    version               BIGINT       NOT NULL DEFAULT 0,
    creation_date         DATETIME(6)  NULL,
    last_updated          DATETIME(6)  NULL,
    UNIQUE KEY uk_exam_mark_sheet (exam_class_subject_id, section_id),
    CONSTRAINT fk_ems_subject FOREIGN KEY (exam_class_subject_id) REFERENCES exam_class_subject (id) ON DELETE CASCADE,
    CONSTRAINT fk_ems_section FOREIGN KEY (section_id) REFERENCES section (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- item_key is P<paper id>, C<component id> or G (a grade entered directly).
-- The subject, paper and component keys have no cascade, so entered marks can never be dropped by a setup change.
CREATE TABLE exam_mark (
    id                         BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    uuid                       BINARY(16)   NOT NULL UNIQUE,
    exam_class_subject_id      BIGINT       NOT NULL,
    academic_student_id        BIGINT       NOT NULL,
    exam_class_subject_part_id BIGINT       NULL,
    exam_subject_component_id  BIGINT       NULL,
    item_key                   VARCHAR(30)  NOT NULL,
    marks                      DECIMAL(6,2) NULL,
    grade_label                VARCHAR(20)  NULL,
    absent                     BIT(1)       NOT NULL DEFAULT b'0',
    creation_date              DATETIME(6)  NULL,
    last_updated               DATETIME(6)  NULL,
    UNIQUE KEY uk_exam_mark (exam_class_subject_id, academic_student_id, item_key),
    CONSTRAINT fk_em_subject FOREIGN KEY (exam_class_subject_id) REFERENCES exam_class_subject (id),
    CONSTRAINT fk_em_student FOREIGN KEY (academic_student_id) REFERENCES academic_students (id) ON DELETE CASCADE,
    CONSTRAINT fk_em_part FOREIGN KEY (exam_class_subject_part_id) REFERENCES exam_class_subject_part (id),
    CONSTRAINT fk_em_component FOREIGN KEY (exam_subject_component_id) REFERENCES exam_subject_component (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- History of changes. Names are copied as text and there are no keys to setup rows, so it outlives them.
CREATE TABLE exam_mark_log (
    id                    BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    uuid                  BINARY(16)   NOT NULL UNIQUE,
    exam_class_subject_id BIGINT       NOT NULL,
    section_id            BIGINT       NOT NULL,
    academic_student_id   BIGINT       NULL,
    student_name          VARCHAR(150) NULL,
    item_label            VARCHAR(120) NOT NULL,
    old_value             VARCHAR(20)  NULL,
    new_value             VARCHAR(20)  NULL,
    reason                VARCHAR(255) NULL,
    source                VARCHAR(10)  NOT NULL,
    changed_by            VARCHAR(100) NOT NULL,
    creation_date         DATETIME(6)  NULL,
    last_updated          DATETIME(6)  NULL,
    KEY ix_exam_mark_log (exam_class_subject_id, section_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
