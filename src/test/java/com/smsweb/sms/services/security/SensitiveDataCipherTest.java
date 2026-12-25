package com.smsweb.sms.services.security;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class SensitiveDataCipherTest {

    private static final String KEY_A = Base64.getEncoder().encodeToString(new byte[32]);
    private static final String KEY_B;
    static {
        byte[] b = new byte[32];
        b[0] = 1;
        KEY_B = Base64.getEncoder().encodeToString(b);
    }

    private final SensitiveDataCipher cipher = new SensitiveDataCipher("", KEY_A);

    @Test
    void roundTripAndRandomIv() {
        String a = cipher.encrypt("123412341234");
        String b = cipher.encrypt("123412341234");
        assertTrue(a.startsWith(SecretCipher.PREFIX));
        assertNotEquals(a, b);
        assertEquals("123412341234", cipher.decrypt(a));
    }

    @Test
    void blankAndNullStayAsTheyAre() {
        assertNull(cipher.encrypt(null));
        assertEquals("", cipher.encrypt(""));
        assertNull(cipher.decrypt(null));
        assertEquals("", cipher.decrypt(""));
        assertNull(cipher.searchHash(" "));
    }

    @Test
    void noDoubleEncryptionAndLegacyPlainTextReadable() {
        String once = cipher.encrypt("9988776655");
        assertEquals(once, cipher.encrypt(once));
        assertEquals("legacy-plain", cipher.decrypt("legacy-plain"));
    }

    @Test
    void searchHashIsStableAndNormalised() {
        String h = cipher.searchHash("Parent@Example.com ");
        assertEquals(64, h.length());
        assertEquals(h, cipher.searchHash("parent@example.com"));
        assertNotEquals(h, new SensitiveDataCipher("", KEY_B).searchHash("parent@example.com"));
    }

    @Test
    void ownPiiKeyWinsOverConfigKey() {
        SensitiveDataCipher own = new SensitiveDataCipher(KEY_B, KEY_A);
        String stored = own.encrypt("secret");
        assertThrows(IllegalStateException.class, () -> cipher.decrypt(stored));
        assertEquals("secret", own.decrypt(stored));
    }

    @Test
    void refusesToSaveWithoutKey() {
        SensitiveDataCipher none = new SensitiveDataCipher("", "");
        assertFalse(none.isConfigured());
        assertThrows(IllegalStateException.class, () -> none.encrypt("123412341234"));
        assertEquals("plain", none.decrypt("plain"));
    }
}
