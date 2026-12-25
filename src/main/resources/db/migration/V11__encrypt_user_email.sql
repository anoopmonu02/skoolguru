-- Email encryption (Dec 2026). users.email is now stored encrypted ("ENC:v1:...", about 1.4x
-- the email length + 35 characters), so the column grows; email_hash is the one-way search
-- fingerprint used for forgot-password and duplicate-email checks. Only the structure changes:
-- SensitiveDataMigrator encrypts existing emails and fills email_hash at the first start-up.
ALTER TABLE `users`
  MODIFY `email` varchar(512) NOT NULL,
  ADD COLUMN `email_hash` varchar(64) DEFAULT NULL,
  ADD INDEX `idx_users_email_hash` (`email_hash`);
