package com.smsweb.sms.services.audit;

import jakarta.persistence.Entity;
import org.springframework.beans.BeanWrapper;
import org.springframework.beans.BeanWrapperImpl;

import java.beans.PropertyDescriptor;
import java.math.BigDecimal;
import java.time.temporal.Temporal;
import java.util.*;

/**
 * Turns an entity into a flat, JSON-ready map for old_value / new_value: plain values (text,
 * numbers, amounts, dates, true/false, enums) and, for links to other records, just their id
 * ("school" -> "schoolId"). Lists are skipped, so nothing large or lazy is loaded.
 */
final class AuditSnapshot {

    private static final Set<String> SKIP = Set.of("class", "hibernateLazyInitializer", "handler",
            "password", "createdBy", "updatedBy", "creationDate", "lastUpdated", "createdAt", "updatedAt");

    private AuditSnapshot() {}

    static Map<String, Object> of(Object entity) {
        if (entity == null) return null;
        Map<String, Object> out = new TreeMap<>();
        BeanWrapper bw = new BeanWrapperImpl(entity);
        for (PropertyDescriptor pd : bw.getPropertyDescriptors()) {
            String name = pd.getName();
            if (SKIP.contains(name) || pd.getReadMethod() == null) continue;
            Class<?> type = pd.getPropertyType();
            if (type == null || Collection.class.isAssignableFrom(type) || Map.class.isAssignableFrom(type)) continue;
            try {
                Object v = bw.getPropertyValue(name);
                if (v == null) { out.put(name, null); continue; }
                if (isPlain(v)) {
                    out.put(name, v);
                } else if (type.isAnnotationPresent(Entity.class) || v.getClass().isAnnotationPresent(Entity.class)
                        || v.getClass().getName().contains("$HibernateProxy")) {
                    Object id = new BeanWrapperImpl(v).getPropertyValue("id");
                    out.put(name + "Id", id);
                }
            } catch (RuntimeException ignored) {
                // unreadable property: leave it out
            }
        }
        return out;
    }

    static boolean isPlain(Object v) {
        return v instanceof CharSequence || v instanceof Number || v instanceof Boolean || v instanceof Date
                || v instanceof Temporal || v instanceof Enum || v instanceof UUID || v instanceof Character
                || v instanceof BigDecimal;
    }

    /** Minimal JSON writer (strings, numbers, booleans, nested maps/lists). */
    static String json(Object v) {
        StringBuilder sb = new StringBuilder();
        write(sb, v);
        return sb.toString();
    }

    private static void write(StringBuilder sb, Object v) {
        if (v == null) { sb.append("null"); return; }
        if (v instanceof Number || v instanceof Boolean) { sb.append(v instanceof BigDecimal b ? b.toPlainString() : v); return; }
        if (v instanceof Map<?, ?> m) {
            sb.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> e : m.entrySet()) {
                if (!first) sb.append(',');
                first = false;
                str(sb, String.valueOf(e.getKey()));
                sb.append(':');
                write(sb, e.getValue());
            }
            sb.append('}');
            return;
        }
        if (v instanceof Collection<?> c) {
            sb.append('[');
            boolean first = true;
            for (Object o : c) { if (!first) sb.append(','); first = false; write(sb, o); }
            sb.append(']');
            return;
        }
        if (v instanceof Object[] arr) { write(sb, Arrays.asList(arr)); return; }
        str(sb, String.valueOf(v));
    }

    private static void str(StringBuilder sb, String s) {
        sb.append('"');
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> { if (c < 0x20) sb.append(String.format("\\u%04x", (int) c)); else sb.append(c); }
            }
        }
        sb.append('"');
    }
}
