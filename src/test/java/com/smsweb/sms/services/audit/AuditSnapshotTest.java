package com.smsweb.sms.services.audit;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AuditSnapshotTest {

    public static class Linked {
        private final Long id;
        public Linked(Long id) { this.id = id; }
        public Long getId() { return id; }
    }

    @jakarta.persistence.Entity
    public static class LinkedEntity extends Linked {
        public LinkedEntity(Long id) { super(id); }
    }

    public static class Sample {
        public Long getId() { return 5L; }
        public BigDecimal getAmount() { return new BigDecimal("1250.50"); }
        public String getStatus() { return "Active"; }
        public String getPassword() { return "secret"; }
        public List<String> getMonths() { return List.of("April"); }
        public LinkedEntity getSchool() { return new LinkedEntity(3L); }
    }

    @Test
    void keepsPlainValuesAndLinkIdsSkipsListsAndPasswords() {
        Map<String, Object> m = AuditSnapshot.of(new Sample());
        assertEquals(new BigDecimal("1250.50"), m.get("amount"));
        assertEquals("Active", m.get("status"));
        assertEquals(3L, m.get("schoolId"));
        assertFalse(m.containsKey("password"));
        assertFalse(m.containsKey("months"));
        assertNull(AuditSnapshot.of(null));
    }

    @Test
    void writesValidJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("amount", new BigDecimal("10.00"));
        m.put("note", "a \"quoted\"\nline");
        m.put("months", List.of("April", "May"));
        m.put("none", null);
        assertEquals("{\"amount\":10.00,\"note\":\"a \\\"quoted\\\"\\nline\",\"months\":[\"April\",\"May\"],\"none\":null}",
                AuditSnapshot.json(m));
    }

    @Test
    void deviceTypeFromUserAgent() {
        assertEquals("MOBILE", MoneyAuditAspect.deviceType("Mozilla/5.0 (Linux; Android 14; Pixel 8) Mobile Safari/537.36"));
        assertEquals("MOBILE", MoneyAuditAspect.deviceType("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)"));
        assertEquals("TABLET", MoneyAuditAspect.deviceType("Mozilla/5.0 (iPad; CPU OS 17_0 like Mac OS X)"));
        assertEquals("TABLET", MoneyAuditAspect.deviceType("Mozilla/5.0 (Linux; Android 13; SM-X200) Safari/537.36"));
        assertEquals("DESKTOP", MoneyAuditAspect.deviceType("Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/131.0"));
        assertEquals("UNKNOWN", MoneyAuditAspect.deviceType(null));
    }
}
