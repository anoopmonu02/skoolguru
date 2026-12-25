package com.smsweb.sms.services.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;

/**
 * The ONE place that encrypts and decrypts sensitive personal data (Aadhaar, APAAR,
 * bank account number, email, ...). Every save path reaches it through
 * {@link SensitiveDataConverter}, so no form, import or API has to call it by hand.
 *
 * Encryption is AES-256-GCM with a random IV, delegated to {@link SecretCipher}, so the
 * stored format is the same "ENC:v1:..." used for system secrets. The same plain value
 * gives a different stored value every time, which means the database cannot be searched
 * by it: fields that must be looked up (email) also store {@link #searchHash(String)}.
 *
 * Key: PII_ENCRYPTION_KEY (Base64 of 32 random bytes, `openssl rand -base64 32`). When it
 * is not set, SMS_CONFIG_ENCRYPTION_KEY is used. Whichever is used must never change on a
 * running installation and must be backed up: without it the data cannot be read back.
 *
 * Rules:
 *  - null and blank values are stored as they are (so "has Aadhaar?" counts keep working);
 *  - a value that is already encrypted is not encrypted twice;
 *  - a legacy plain-text value is returned unchanged by decrypt(), so existing rows keep
 *    working until the one-time migration has encrypted them;
 *  - saving fails (IllegalStateException) when no valid key is configured, rather than
 *    silently writing plain text.
 * No value and no key is ever written to a log.
 */
@Component
public class SensitiveDataCipher {

    private static final Logger log = LoggerFactory.getLogger(SensitiveDataCipher.class);

    /** Label mixed into the key so the search-hash key differs from the encryption key. */
    private static final byte[] HASH_KEY_LABEL = "skoolguru-pii-search-hash-v1".getBytes(StandardCharsets.UTF_8);

    private final SecretCipher cipher;
    private final SecretKeySpec hashKey; // null when no valid key is configured

    /** The Spring-managed instance, for JPA entity listeners (which Hibernate creates itself). */
    private static volatile SensitiveDataCipher current;

    /** The configured instance; null only before the Spring context has created it. */
    public static SensitiveDataCipher current() {
        return current;
    }

    public SensitiveDataCipher(@Value("${PII_ENCRYPTION_KEY:}") String piiKey,
                               @Value("${SMS_CONFIG_ENCRYPTION_KEY:}") String configKey) {
        boolean ownKey = piiKey != null && !piiKey.isBlank();
        String base64Key = ownKey ? piiKey : configKey;
        this.cipher = new SecretCipher(base64Key);
        this.hashKey = cipher.isConfigured() ? deriveHashKey(base64Key) : null;
        current = this;
        if (cipher.isConfigured()) {
            log.info("Sensitive data encryption is ON (key: {}).",
                    ownKey ? "PII_ENCRYPTION_KEY" : "SMS_CONFIG_ENCRYPTION_KEY");
        } else {
            log.warn("Sensitive data encryption key is missing or invalid: students with Aadhaar, APAAR, "
                    + "account number or email cannot be saved until PII_ENCRYPTION_KEY or SMS_CONFIG_ENCRYPTION_KEY is set.");
        }
    }

    /** True when a valid key is available. */
    public boolean isConfigured() {
        return cipher.isConfigured();
    }

    /** True when the stored value is already in the encrypted format. */
    public boolean isEncrypted(String value) {
        return cipher.isEncrypted(value);
    }

    /** Plain value -> stored value. */
    public String encrypt(String plain) {
        if (plain == null || plain.isBlank() || cipher.isEncrypted(plain)) {
            return plain;
        }
        return cipher.encrypt(plain);
    }

    /** Stored value -> plain value. */
    public String decrypt(String stored) {
        if (stored == null || stored.isBlank()) {
            return stored;
        }
        return cipher.decrypt(stored);
    }

    /**
     * One-way fingerprint for looking a value up without decrypting every row
     * (forgot-password and duplicate-email checks). Trimmed and lower-cased first, so
     * "A@x.com " and "a@x.com" match. Returns 64 hex characters, or null for a blank value.
     */
    public String searchHash(String plain) {
        if (plain == null || plain.isBlank()) {
            return null;
        }
        if (hashKey == null) {
            throw new IllegalStateException("Cannot hash: no sensitive data encryption key is configured.");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(hashKey);
            byte[] out = mac.doFinal(plain.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(out);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not hash the value.", e);
        }
    }

    private static SecretKeySpec deriveHashKey(String base64Key) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            sha.update(Base64.getDecoder().decode(base64Key.trim()));
            sha.update(HASH_KEY_LABEL);
            return new SecretKeySpec(sha.digest(), "HmacSHA256");
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            return null;
        }
    }
}
