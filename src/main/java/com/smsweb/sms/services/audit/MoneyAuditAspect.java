package com.smsweb.sms.services.audit;

import com.smsweb.sms.models.admin.AcademicYear;
import com.smsweb.sms.models.admin.School;
import com.smsweb.sms.models.audit.AuditLog;
import com.smsweb.sms.services.security.ClientIpResolver;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.lang.annotation.Annotation;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Writes one audit_log row for every call of an @AuditMoney controller method (see AuditMoney).
 *
 * Safety: everything this aspect does around the real method is wrapped - if reading the "before"
 * value, working out the outcome or writing the row fails, it is logged and the money operation
 * runs and returns exactly as it would without auditing. Exceptions from the method itself are
 * recorded (outcome FAILED) and re-thrown unchanged.
 */
@Aspect
@Component
public class MoneyAuditAspect {

    private static final Logger log = LoggerFactory.getLogger(MoneyAuditAspect.class);
    private static final Set<String> ERROR_KEYS = Set.of("error", "data_error", "empty_response", "fee_submission_not_allowed");
    private static final List<String> STUDENT_KEYS = List.of("academicStudent.id", "academicStudentId", "studentId", "academicStudent");
    private static final List<String> REASON_KEYS = List.of("reason", "cancelReason", "cancelRemark", "remark", "openingBalanceRemark");

    @PersistenceContext
    private EntityManager em;

    private final AuditLogService auditLogService;
    private final ClientIpResolver clientIpResolver;

    public MoneyAuditAspect(AuditLogService auditLogService, ClientIpResolver clientIpResolver) {
        this.auditLogService = auditLogService;
        this.clientIpResolver = clientIpResolver;
    }

    @Around("@annotation(audit)")
    public Object around(ProceedingJoinPoint pjp, AuditMoney audit) throws Throwable {
        Long entityId = null;
        Map<String, Object> before = null;
        try {
            entityId = findId(pjp, audit);
            if (entityId != null && audit.entity() != void.class) {
                before = AuditSnapshot.of(em.find(audit.entity(), entityId)); // copied now, before any change
            }
        } catch (RuntimeException e) {
            log.warn("AUDIT could not read the before-value for {} ({}): {}", audit.action(), audit.entity().getSimpleName(), e.toString());
        }

        AuditContext.start();
        Object result = null;
        Throwable failure = null;
        try {
            result = pjp.proceed();
            return result;
        } catch (Throwable t) {
            failure = t;
            throw t;
        } finally {
            try {
                write(pjp, audit, entityId, before, result, failure);
            } catch (RuntimeException e) {
                log.error("AUDIT-WRITE-FAILED action={} - the operation itself is not affected", audit.action(), e);
            } finally {
                AuditContext.clear();
            }
        }
    }

    private void write(ProceedingJoinPoint pjp, AuditMoney audit, Long entityId, Map<String, Object> before,
                       Object result, Throwable failure) {
        HttpServletRequest request = currentRequest();
        Map<String, Object> extras = AuditContext.current() != null ? AuditContext.current() : Map.of();
        Map<String, Object> params = requestValues(pjp, request);

        if (extras.get("__entityId") instanceof Long id) entityId = id;
        if (entityId == null && audit.idFrom() == AuditMoney.IdSource.ARG_ID) entityId = findId(pjp, audit); // id set by the save
        Map<String, Object> after = null;
        if (entityId != null && audit.entity() != void.class && failure == null) {
            try {
                after = AuditSnapshot.of(em.find(audit.entity(), entityId));
            } catch (RuntimeException e) {
                log.debug("AUDIT after-value not readable: {}", e.toString());
            }
        }

        Map<String, Object> newValue = new LinkedHashMap<>();
        if (after != null) newValue.put("record", after);
        newValue.put("request", params);
        extras.forEach((k, v) -> { if (!k.startsWith("__")) newValue.put(k, v); });
        if (failure != null) newValue.put("error", failure.getClass().getSimpleName());

        AuditLog row = new AuditLog();
        row.setAction(audit.action());
        row.setEntityType(audit.entity() != void.class ? audit.entity().getSimpleName() : null);
        row.setEntityId(entityId);
        row.setOldValue(before != null ? AuditSnapshot.json(before) : null);
        row.setNewValue(AuditSnapshot.json(newValue));
        row.setOutcome(outcome(pjp, result, failure));
        row.setStudentId(firstLong(params, STUDENT_KEYS, before, after));
        String reason = firstText(params, REASON_KEYS);
        row.setReason(reason != null ? reason : (audit.defaultReason().isBlank() ? null : audit.defaultReason()));

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null) {
            row.setUsername(auth.getName());
            row.setUserRole(auth.getAuthorities().stream().map(GrantedAuthority::getAuthority).collect(Collectors.joining(",")));
        }
        if (request != null) {
            HttpSession session = request.getSession(false);
            if (session != null) {
                row.setSessionRef(sessionRef(session.getId()));
                if (session.getAttribute("school") instanceof School s) row.setSchoolId(s.getId());
                if (session.getAttribute("activeAcademicYear") instanceof AcademicYear y) row.setAcademicYearId(y.getId());
            }
            try { row.setIpAddress(clientIpResolver.resolve(request)); } catch (RuntimeException ignored) { row.setIpAddress(request.getRemoteAddr()); }
            String ua = request.getHeader("User-Agent");
            row.setUserAgent(ua != null && ua.length() > 512 ? ua.substring(0, 512) : ua);
            row.setDeviceType(deviceType(ua));
        }
        auditLogService.record(row);
    }

    // ── outcome ──────────────────────────────────────────────────────────────

    private String outcome(ProceedingJoinPoint pjp, Object result, Throwable failure) {
        if (failure != null) return "FAILED";
        if (result instanceof ResponseEntity<?> re) {
            if (!re.getStatusCode().is2xxSuccessful()) return "FAILED";
            if (re.getBody() instanceof Map<?, ?> body && body.keySet().stream().anyMatch(k -> ERROR_KEYS.contains(String.valueOf(k)))) return "FAILED";
            return "SUCCESS";
        }
        for (Object arg : pjp.getArgs()) {
            if (arg instanceof RedirectAttributes ra && ra.getFlashAttributes().keySet().stream().anyMatch(ERROR_KEYS::contains)) return "FAILED";
            if (arg instanceof Model m && m.asMap().keySet().stream().anyMatch(ERROR_KEYS::contains)) return "FAILED";
            if (arg instanceof BindingResult br && br.hasErrors()) return "FAILED";
        }
        return "SUCCESS";
    }

    // ── id, request values ───────────────────────────────────────────────────

    private Long findId(ProceedingJoinPoint pjp, AuditMoney audit) {
        Object[] args = pjp.getArgs();
        Annotation[][] anns = ((MethodSignature) pjp.getSignature()).getMethod().getParameterAnnotations();
        switch (audit.idFrom()) {
            case PATH_ID -> {
                for (int i = 0; i < args.length; i++) {
                    for (Annotation a : anns[i]) if (a instanceof PathVariable) return toLong(args[i]);
                }
            }
            case ARG_ID -> {
                for (Object arg : args) {
                    if (arg != null && audit.entity().isInstance(arg)) return toLong(new BeanWrapperImpl(arg).getPropertyValue("id"));
                }
            }
            case BODY_KEY -> {
                Object v = requestValues(pjp, currentRequest()).get(audit.idKey());
                return toLong(v);
            }
            default -> { }
        }
        return null;
    }

    /** Request parameters plus any @RequestBody map, without CSRF tokens or passwords. */
    private Map<String, Object> requestValues(ProceedingJoinPoint pjp, HttpServletRequest request) {
        Map<String, Object> out = new TreeMap<>();
        if (request != null) {
            request.getParameterMap().forEach((k, v) -> {
                if (!skipKey(k)) out.put(k, v == null ? null : (v.length == 1 ? v[0] : Arrays.asList(v)));
            });
        }
        Object[] args = pjp.getArgs();
        Annotation[][] anns = ((MethodSignature) pjp.getSignature()).getMethod().getParameterAnnotations();
        for (int i = 0; i < args.length; i++) {
            for (Annotation a : anns[i]) {
                if (a instanceof RequestBody && args[i] instanceof Map<?, ?> body) {
                    body.forEach((k, v) -> { if (!skipKey(String.valueOf(k))) out.put(String.valueOf(k), v); });
                }
            }
        }
        return out;
    }

    private static boolean skipKey(String k) {
        String l = k.toLowerCase(Locale.ROOT);
        return l.startsWith("_csrf") || l.contains("password") || l.contains("token") || l.equals("cf-turnstile-response");
    }

    private static HttpServletRequest currentRequest() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes a ? a.getRequest() : null;
    }

    private static Long firstLong(Map<String, Object> params, List<String> keys, Map<String, Object> before, Map<String, Object> after) {
        for (String k : keys) {
            Long v = toLong(params.get(k));
            if (v != null) return v;
        }
        for (Map<String, Object> m : Arrays.asList(after, before)) {
            if (m != null && m.get("academicStudentId") != null) return toLong(m.get("academicStudentId"));
        }
        return null;
    }

    private static String firstText(Map<String, Object> params, List<String> keys) {
        for (String k : keys) {
            Object v = params.get(k);
            if (v != null && !String.valueOf(v).isBlank()) return String.valueOf(v);
        }
        return null;
    }

    private static Long toLong(Object v) {
        if (v == null) return null;
        if (v instanceof Number n) return n.longValue();
        try {
            return Long.parseLong(String.valueOf(v).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Short one-way fingerprint of the login session (the raw session id works like a password, so it is never stored). */
    static String sessionRef(String sessionId) {
        if (sessionId == null) return null;
        try {
            byte[] d = java.security.MessageDigest.getInstance("SHA-256").digest(sessionId.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(d).substring(0, 16);
        } catch (java.security.NoSuchAlgorithmException e) {
            return null;
        }
    }

    /** Rough device kind from the browser's User-Agent (can be faked; the login is what identifies the person). */
    static String deviceType(String ua) {
        if (ua == null || ua.isBlank()) return "UNKNOWN";
        String l = ua.toLowerCase(Locale.ROOT);
        if (l.contains("ipad") || l.contains("tablet") || (l.contains("android") && !l.contains("mobile"))) return "TABLET";
        if (l.contains("mobi") || l.contains("iphone") || l.contains("android")) return "MOBILE";
        if (l.contains("okhttp") || l.contains("dart")) return "APP";
        return "DESKTOP";
    }
}
