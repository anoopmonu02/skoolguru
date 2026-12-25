package com.smsweb.sms.services.security;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

/**
 * Runs once at every start-up (cheap when there is nothing to do):
 *
 *  1. KEY CHECK - if the database already holds encrypted student data, the configured key
 *     must be able to read it. A missing or wrong key STOPS the start-up, so the app can never
 *     run half-broken or save new values with a different key.
 *  2. UPGRADE - every Aadhaar / APAAR / account number still stored as plain text is
 *     encrypted in place, 200 rows per transaction. Idempotent: encrypted and blank values are
 *     skipped, so a restart after an interruption simply carries on.
 *
 * Uses native SQL on purpose: loading the entities would decrypt them and Hibernate would see
 * no change, so nothing would be written. Values are never logged.
 *  3. EMAIL FINGERPRINT - fills users.email_hash for users saved before this release.
 *
 * Add a column to TARGETS when another field gets @Convert(SensitiveDataConverter).
 */
@Component
public class SensitiveDataMigrator {

    private static final Logger log = LoggerFactory.getLogger(SensitiveDataMigrator.class);
    private static final int BATCH = 200;

    /** table -> encrypted columns. Table and column names are constants, never user input. */
    record Target(String table, List<String> columns) {}

    static final List<Target> TARGETS = List.of(
            new Target("students", List.of("aadhar_no", "apaar_id", "account_no")),
            new Target("bank_change_log", List.of("old_account_no", "new_account_no")),
            new Target("users", List.of("email")));

    @PersistenceContext
    private EntityManager em;

    private final SensitiveDataCipher cipher;
    private final TransactionTemplate tx;

    public SensitiveDataMigrator(SensitiveDataCipher cipher, PlatformTransactionManager txManager) {
        this.cipher = cipher;
        this.tx = new TransactionTemplate(txManager);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void checkKeyAndEncryptPlainValues() {
        verifyKeyCanReadExistingData();
        if (!cipher.isConfigured()) {
            log.warn("Sensitive data upgrade skipped: no encryption key configured.");
            return;
        }
        for (Target t : TARGETS) {
            int total = 0;
            int done;
            do {
                done = tx.execute(status -> encryptOneBatch(t));
                total += done;
            } while (done == BATCH);
            if (total > 0) {
                log.info("Sensitive data upgrade: encrypted {} row(s) in table '{}'.", total, t.table());
            }
        }
        int hashed = 0;
        int done;
        do {
            done = tx.execute(status -> fillEmailHashes());
            hashed += done;
        } while (done == BATCH);
        if (hashed > 0) {
            log.info("Sensitive data upgrade: filled the email search fingerprint for {} user(s).", hashed);
        }
    }

    /** users.email_hash for rows saved before this release (new saves get it from UserEmailHashListener). */
    private int fillEmailHashes() {
        @SuppressWarnings("unchecked")
        List<Object[]> rows = em.createNativeQuery(
                        "SELECT id, email FROM users WHERE email <> '' AND email_hash IS NULL ORDER BY id LIMIT " + BATCH)
                .getResultList();
        for (Object[] row : rows) {
            String plain = cipher.decrypt((String) row[1]);
            em.createNativeQuery("UPDATE users SET email_hash = ?1 WHERE id = ?2")
                    .setParameter(1, cipher.searchHash(plain))
                    .setParameter(2, ((Number) row[0]).longValue())
                    .executeUpdate();
        }
        return rows.size();
    }

    /** Throws (and so stops the start-up) when encrypted data exists that the current key cannot read. */
    void verifyKeyCanReadExistingData() {
        for (Target t : TARGETS) {
            for (String col : t.columns()) {
                List<?> sample = em.createNativeQuery(
                                "SELECT " + col + " FROM " + t.table() + " WHERE " + col + " LIKE 'ENC:v1:%' LIMIT 1")
                        .getResultList();
                if (sample.isEmpty()) continue;
                if (!cipher.isConfigured()) {
                    throw new IllegalStateException("Encrypted student data found in " + t.table() + "." + col
                            + " but no encryption key is configured. Set the original SMS_CONFIG_ENCRYPTION_KEY "
                            + "(or PII_ENCRYPTION_KEY) in deploy/.env. The app will not start without it.");
                }
                try {
                    cipher.decrypt((String) sample.get(0));
                } catch (IllegalStateException e) {
                    throw new IllegalStateException("The configured encryption key cannot read the encrypted student "
                            + "data in " + t.table() + "." + col + " (wrong or changed key). Restore the original key in "
                            + "deploy/.env. The app will not start, so nothing is saved with the wrong key.", e);
                }
            }
        }
    }

    private int encryptOneBatch(Target t) {
        StringBuilder where = new StringBuilder();
        for (String c : t.columns()) {
            if (where.length() > 0) where.append(" OR ");
            where.append("(").append(c).append(" <> '' AND ").append(c).append(" NOT LIKE 'ENC:v1:%')");
        }
        String select = "SELECT id, " + String.join(", ", t.columns()) + " FROM " + t.table()
                + " WHERE " + where + " ORDER BY id LIMIT " + BATCH;
        @SuppressWarnings("unchecked")
        List<Object[]> rows = em.createNativeQuery(select).getResultList();

        StringBuilder set = new StringBuilder();
        for (int i = 0; i < t.columns().size(); i++) {
            if (i > 0) set.append(", ");
            set.append(t.columns().get(i)).append(" = ?").append(i + 1);
        }
        String update = "UPDATE " + t.table() + " SET " + set + " WHERE id = ?" + (t.columns().size() + 1);

        for (Object[] row : rows) {
            var q = em.createNativeQuery(update);
            for (int i = 0; i < t.columns().size(); i++) {
                q.setParameter(i + 1, cipher.encrypt((String) row[i + 1]));
            }
            q.setParameter(t.columns().size() + 1, ((Number) row[0]).longValue());
            q.executeUpdate();
        }
        return rows.size();
    }
}
