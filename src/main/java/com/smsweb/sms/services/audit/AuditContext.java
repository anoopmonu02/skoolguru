package com.smsweb.sms.services.audit;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Per-request extras a controller can hand to MoneyAuditAspect, for values only known after the
 * service has run (e.g. the id and receipt number of a fee submission just created).
 * Calling these outside an @AuditMoney method is harmless (nothing is recorded).
 */
public final class AuditContext {

    private static final ThreadLocal<Map<String, Object>> CURRENT = new ThreadLocal<>();

    private AuditContext() {}

    static void start() { CURRENT.set(new LinkedHashMap<>()); }
    static Map<String, Object> current() { return CURRENT.get(); }
    static void clear() { CURRENT.remove(); }

    /** Id of the record the operation created or changed. */
    public static void entityId(Long id) { put("__entityId", id); }

    /** Extra value shown in new_value (e.g. receiptNo). */
    public static void put(String key, Object value) {
        Map<String, Object> m = CURRENT.get();
        if (m != null) m.put(key, value);
    }
}
