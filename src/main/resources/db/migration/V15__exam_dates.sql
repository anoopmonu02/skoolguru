-- V15: an examination now has a start date and an end date.
-- The old single date becomes the start date; existing rows get the same end date.
ALTER TABLE exam_details
    RENAME COLUMN exam_declared_date TO exam_start_date,
    ADD COLUMN exam_end_date DATETIME(6) NULL;

UPDATE exam_details SET exam_end_date = exam_start_date;

ALTER TABLE exam_details MODIFY exam_end_date DATETIME(6) NOT NULL;
