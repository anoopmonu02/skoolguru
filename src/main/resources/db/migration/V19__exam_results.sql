-- Examination module, Part 2 stage 2: processed results. A snapshot, rebuilt each time results are processed.

CREATE TABLE exam_result_run (
    id              BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    uuid            BINARY(16)   NOT NULL UNIQUE,
    exam_details_id BIGINT       NOT NULL,
    grade_id        BIGINT       NOT NULL,
    medium_id       BIGINT       NOT NULL,
    processed_by    VARCHAR(100) NOT NULL,
    processed_at    DATETIME(6)  NOT NULL,
    signature       VARCHAR(64)  NOT NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    creation_date   DATETIME(6)  NULL,
    last_updated    DATETIME(6)  NULL,
    UNIQUE KEY uk_exam_result_run (exam_details_id, grade_id, medium_id),
    CONSTRAINT fk_err_exam FOREIGN KEY (exam_details_id) REFERENCES exam_details (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE exam_result (
    id                  BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    uuid                BINARY(16)   NOT NULL UNIQUE,
    exam_result_run_id  BIGINT       NOT NULL,
    academic_student_id BIGINT       NOT NULL,
    roll_no             INT          NULL,
    sr_no               VARCHAR(50)  NULL,
    student_name        VARCHAR(200) NOT NULL,
    father_name         VARCHAR(200) NULL,
    section_id          BIGINT       NULL,
    section_name        VARCHAR(50)  NULL,
    total               DECIMAL(8,2) NOT NULL,
    max_total           DECIMAL(8,2) NOT NULL,
    percent             DECIMAL(5,2) NOT NULL,
    result              VARCHAR(10)  NOT NULL,
    division            VARCHAR(20)  NULL,
    rank_no             INT          NULL,
    creation_date       DATETIME(6)  NULL,
    last_updated        DATETIME(6)  NULL,
    UNIQUE KEY uk_exam_result (exam_result_run_id, academic_student_id),
    CONSTRAINT fk_er_run FOREIGN KEY (exam_result_run_id) REFERENCES exam_result_run (id) ON DELETE CASCADE,
    CONSTRAINT fk_er_student FOREIGN KEY (academic_student_id) REFERENCES academic_students (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE exam_result_subject (
    id                    BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    uuid                  BINARY(16)   NOT NULL UNIQUE,
    exam_result_id        BIGINT       NOT NULL,
    exam_class_subject_id BIGINT       NOT NULL,
    subject_name          VARCHAR(150) NOT NULL,
    sort_order            INT          NOT NULL,
    graded                BIT          NOT NULL,
    counted               BIT          NOT NULL,
    obtained              DECIMAL(8,2) NULL,
    max_marks             DECIMAL(8,2) NULL,
    grade_label           VARCHAR(20)  NULL,
    absent                BIT          NOT NULL,
    passed                BIT          NOT NULL,
    creation_date         DATETIME(6)  NULL,
    last_updated          DATETIME(6)  NULL,
    UNIQUE KEY uk_exam_result_subject (exam_result_id, exam_class_subject_id),
    CONSTRAINT fk_ers_result FOREIGN KEY (exam_result_id) REFERENCES exam_result (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- Paper-wise marks of a subject, for report cards.
CREATE TABLE exam_result_paper (
    exam_result_subject_id BIGINT       NOT NULL,
    paper_order            INT          NOT NULL,
    label                  VARCHAR(100) NOT NULL,
    obtained               DECIMAL(8,2) NOT NULL,
    max_marks              DECIMAL(8,2) NOT NULL,
    absent                 BIT          NOT NULL,
    passed                 BIT          NOT NULL,
    PRIMARY KEY (exam_result_subject_id, paper_order),
    CONSTRAINT fk_erp_subject FOREIGN KEY (exam_result_subject_id) REFERENCES exam_result_subject (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
