-- Mid Session Migration: link a migrated student's new enrollment row to the old one.
--
-- Nullable self reference on academic_students. Set only by Students > Mid Session Migration
-- (AcademicStudent.carriedFromAcademicStudent); NULL for every other row, so no existing data changes.
-- No fee table is touched and no fee row is copied. MySQL 5.7 and 8 compatible.
-- On MySQL 5.7, ALTER on a live table: deploy during a quiet period (maintenance mode).

ALTER TABLE academic_students ADD COLUMN carried_from_academic_student_id BIGINT NULL;

ALTER TABLE academic_students
  ADD CONSTRAINT fk_academic_students_carried_from
  FOREIGN KEY (carried_from_academic_student_id) REFERENCES academic_students(id);

-- One old row can be migrated out only once, so at most one new row may point to it.
-- MySQL allows many NULLs in a unique index, so ordinary rows are not affected.
ALTER TABLE academic_students
  ADD CONSTRAINT uk_academic_students_carried_from
  UNIQUE (carried_from_academic_student_id);
