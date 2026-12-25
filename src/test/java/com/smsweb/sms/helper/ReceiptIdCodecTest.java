package com.smsweb.sms.helper;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.*;

class ReceiptIdCodecTest {

    private static MockEnvironment env(String profile) {
        MockEnvironment e = new MockEnvironment();
        if (profile != null) e.setActiveProfiles(profile);
        return e;
    }

    @Test
    void productionRefusesMissingShortOrPublicSalt() {
        for (String bad : new String[]{null, "", "short", ReceiptIdCodec.PUBLIC_DEFAULT_SALT}) {
            assertThrows(IllegalStateException.class, () -> new ReceiptIdCodec(bad, env("prod")), String.valueOf(bad));
        }
    }

    @Test
    void developmentOnlyWarnsAndStillWorks() {
        ReceiptIdCodec codec = new ReceiptIdCodec(ReceiptIdCodec.PUBLIC_DEFAULT_SALT, env("dev"));
        assertEquals(42L, codec.decode(codec.encode(42L)));
    }

    @Test
    void customerSaltRoundTripsAndDiffersFromOtherCustomers() {
        ReceiptIdCodec a = new ReceiptIdCodec("3f9c2b7a1e8d4c6b9a0f2e1d3c4b5a69", env("prod"));
        ReceiptIdCodec b = new ReceiptIdCodec("0a1b2c3d4e5f60718293a4b5c6d7e8f9", env("prod"));
        assertEquals(154L, a.decode(a.encode(154L)));
        assertNotEquals(a.encode(154L), b.encode(154L));
        assertNull(b.decode(a.encode(154L)));
    }
}
