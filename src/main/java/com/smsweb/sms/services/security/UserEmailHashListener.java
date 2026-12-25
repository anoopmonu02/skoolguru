package com.smsweb.sms.services.security;

import com.smsweb.sms.models.Users.UserEntity;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;

/**
 * Recomputes users.email_hash from the (plain, in-memory) email before every insert and update,
 * so every save path - student registration, edit, bulk import, migration, mobile app, employee
 * and admin user screens - keeps the search fingerprint correct without calling anything.
 */
public class UserEmailHashListener {

    @PrePersist
    @PreUpdate
    public void updateEmailHash(UserEntity user) {
        SensitiveDataCipher cipher = SensitiveDataCipher.current();
        if (cipher == null || !cipher.isConfigured()) {
            return; // no key: the email converter refuses the save anyway (non-blank email)
        }
        user.setEmailHash(cipher.searchHash(user.getEmail()));
    }
}
