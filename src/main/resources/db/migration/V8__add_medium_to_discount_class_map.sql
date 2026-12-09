-- medium_id on discount_class_map, so a grade can have a separate mapping per medium (entity unique key uk_discountclassmap:
-- grade_id, medium_id, discounthead_id, academic_year_id, school_id). Replaces the hand-run db/add_medium_to_discount_class_map.sql.
-- Idempotent (MySQL 5.7 has no ADD COLUMN IF NOT EXISTS, so every step checks information_schema first):
-- databases that already ran the old script are left as they are. Existing rows are backfilled to medium 1
-- (Hindi), the same default the old script used.

-- 1. Column
SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS
           WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'discount_class_map' AND COLUMN_NAME = 'medium_id');
SET @s := IF(@c = 0, 'ALTER TABLE discount_class_map ADD COLUMN medium_id BIGINT NULL AFTER grade_id', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

-- 2. Backfill (only when medium 1 exists)
UPDATE discount_class_map SET medium_id = 1
 WHERE medium_id IS NULL AND EXISTS (SELECT 1 FROM medium WHERE id = 1);

-- 3. Foreign key to medium, unless one already exists on the column
SET @c := (SELECT COUNT(*) FROM information_schema.KEY_COLUMN_USAGE
           WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'discount_class_map' AND COLUMN_NAME = 'medium_id'
             AND REFERENCED_TABLE_NAME = 'medium');
SET @s := IF(@c = 0, 'ALTER TABLE discount_class_map ADD CONSTRAINT fk_discount_class_map_medium FOREIGN KEY (medium_id) REFERENCES medium (id)', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

-- 4. Unique key with medium. The old key (grade_id, discounthead_id, academic_year_id, school_id) also serves the grade_id foreign key, so a plain
--    grade_id index is added first, then the old key is replaced. Skipped when the key already has medium_id.
SET @hasMedium := (SELECT COUNT(*) FROM information_schema.STATISTICS
                   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'discount_class_map' AND INDEX_NAME = 'uk_discountclassmap' AND COLUMN_NAME = 'medium_id');
SET @hasGradeIdx := (SELECT COUNT(*) FROM information_schema.STATISTICS
                     WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'discount_class_map' AND INDEX_NAME = 'idx_discount_class_map_grade');
SET @s := IF(@hasMedium = 0 AND @hasGradeIdx = 0, 'ALTER TABLE discount_class_map ADD KEY idx_discount_class_map_grade (grade_id)', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
SET @hasOld := (SELECT COUNT(*) FROM information_schema.STATISTICS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'discount_class_map' AND INDEX_NAME = 'uk_discountclassmap');
SET @s := IF(@hasMedium = 0 AND @hasOld > 0, 'ALTER TABLE discount_class_map DROP INDEX uk_discountclassmap', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
SET @s := IF(@hasMedium = 0, 'ALTER TABLE discount_class_map ADD CONSTRAINT uk_discountclassmap UNIQUE (grade_id, medium_id, discounthead_id, academic_year_id, school_id)', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
