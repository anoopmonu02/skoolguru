-- Sensitive student data encryption (Dec 2026): Aadhaar, APAAR and bank account number are now
-- stored encrypted ("ENC:v1:..." about 63-71 characters), so the 12-character columns must grow.
-- Only the column size changes; no value is touched here. Existing plain values are encrypted
-- by SensitiveDataMigrator at the first start-up after this release.
ALTER TABLE `students`
  MODIFY `aadhar_no`  varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  MODIFY `apaar_id`   varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  MODIFY `account_no` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL;
-- bank_change_log.old_account_no / new_account_no are already varchar(255): no change needed.
