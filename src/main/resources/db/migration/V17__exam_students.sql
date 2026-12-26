-- Examination module, stage 3: optional subject choice and exam roll numbers.
CREATE TABLE student_subject_choice (
    id                  BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    uuid                BINARY(16)   NOT NULL UNIQUE,
    academic_student_id BIGINT       NOT NULL,
    academic_year_id    BIGINT       NOT NULL,
    group_code          VARCHAR(30)  NOT NULL,
    subject_id          BIGINT       NOT NULL,
    creation_date       DATETIME(6)  NULL,
    last_updated        DATETIME(6)  NULL,
    UNIQUE KEY uk_student_subject_choice (academic_student_id, academic_year_id, group_code, subject_id),
    CONSTRAINT fk_ssc_student FOREIGN KEY (academic_student_id) REFERENCES academic_students (id) ON DELETE CASCADE,
    CONSTRAINT fk_ssc_year FOREIGN KEY (academic_year_id) REFERENCES academic_year (id),
    CONSTRAINT fk_ssc_subject FOREIGN KEY (subject_id) REFERENCES subject (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- grade_id and medium_id keep where the roll number was given, even if the student moves later.
CREATE TABLE exam_student (
    id                    BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    uuid                  BINARY(16)   NOT NULL UNIQUE,
    exam_details_id       BIGINT       NOT NULL,
    academic_student_id   BIGINT       NOT NULL,
    grade_id              BIGINT       NOT NULL,
    medium_id             BIGINT       NOT NULL,
    roll_no               INT          NOT NULL,
    eligible              BIT(1)       NOT NULL DEFAULT b'1',
    eligibility_note      VARCHAR(255) NULL,
    admit_card_printed_at DATETIME(6)  NULL,
    creation_date         DATETIME(6)  NULL,
    last_updated          DATETIME(6)  NULL,
    UNIQUE KEY uk_exam_student (exam_details_id, academic_student_id),
    UNIQUE KEY uk_exam_student_roll (exam_details_id, roll_no),
    CONSTRAINT fk_es_exam FOREIGN KEY (exam_details_id) REFERENCES exam_details (id),
    CONSTRAINT fk_es_student FOREIGN KEY (academic_student_id) REFERENCES academic_students (id) ON DELETE CASCADE,
    CONSTRAINT fk_es_grade FOREIGN KEY (grade_id) REFERENCES grade (id),
    CONSTRAINT fk_es_medium FOREIGN KEY (medium_id) REFERENCES medium (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
