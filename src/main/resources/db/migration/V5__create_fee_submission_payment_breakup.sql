-- Cash/Online split of a fee submission (entity FeeSubmissionPaymentBreakup). 1 row for Cash-only or
-- Online-only, 2 rows for a "Both" payment. Replaces the hand-run db/create_fee_submission_payment_breakup.sql.
-- Idempotent: databases that already ran that script are left as they are. MySQL 5.7 and 8 compatible.
CREATE TABLE IF NOT EXISTS fee_submission_payment_breakup (
    id                 BIGINT        NOT NULL AUTO_INCREMENT,
    fee_submission_id  BIGINT        NOT NULL,
    payment_mode       VARCHAR(20)   NOT NULL,
    amount             DECIMAL(12,2) NOT NULL,
    description        VARCHAR(500)  NULL,
    creation_date      DATETIME(6)   NULL,
    updation_date      DATETIME(6)   NULL,
    PRIMARY KEY (id),
    KEY idx_fspb_fee_submission (fee_submission_id),
    CONSTRAINT fk_fspb_fee_submission FOREIGN KEY (fee_submission_id) REFERENCES fee_submission (id)
) ENGINE=InnoDB;
