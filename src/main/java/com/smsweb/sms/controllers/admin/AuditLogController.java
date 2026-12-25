package com.smsweb.sms.controllers.admin;

import com.smsweb.sms.controllers.BaseController;
import com.smsweb.sms.models.admin.School;
import com.smsweb.sms.models.audit.AuditLog;
import com.smsweb.sms.models.student.AcademicStudent;
import com.smsweb.sms.repositories.audit.AuditLogRepository;
import com.smsweb.sms.repositories.student.AcademicStudentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Admin > Audit Log: read-only list of money changes (audit_log). Admin and Super Admin only.
 * Default range: the last 7 days; any range up to 366 days can be chosen. Admins see their own
 * branch (from the session, never from the request); a super admin with no branch selected sees all.
 */
@Controller
@RequestMapping("/admin/audit-log")
@PreAuthorize("hasAnyRole('ROLE_ADMIN','ROLE_SUPERADMIN')")
public class AuditLogController extends BaseController {

    private static final Logger log = LoggerFactory.getLogger(AuditLogController.class);
    private static final int MAX_DAYS = 366;
    private static final int MAX_ROWS = 5000;
    private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

    /** Dashboard groups, in card order. An action belongs to the first group whose prefix it starts with. */
    static final List<String[]> GROUPS = List.of(
            new String[]{"FEES", "Fee submissions", "FEE_SUBMIT,BALANCE_PAYMENT"},
            new String[]{"CANCELLED", "Cancelled fees", "FEE_CANCEL"},
            new String[]{"DISCOUNTS", "Discount changes", "DISCOUNT_,SIBLING_DISCOUNT_,FULL_PAYMENT_"},
            new String[]{"STRUCTURE", "Fee structure & settings", "FEE_STRUCTURE_,FEE_MONTH_,FEE_HEAD_,FEE_DATE_,FINE_"},
            new String[]{"OPENING", "Opening balance", "OPENING_BALANCE_"});

    static String groupOf(String action) {
        if (action == null) return "OTHER";
        for (String[] g : GROUPS) {
            for (String prefix : g[2].split(",")) {
                if (action.equals(prefix) || (prefix.endsWith("_") && action.startsWith(prefix))) return g[0];
            }
        }
        return "OTHER";
    }

    private final AuditLogRepository auditLogRepository;
    private final AcademicStudentRepository academicStudentRepository;

    public AuditLogController(AuditLogRepository auditLogRepository, AcademicStudentRepository academicStudentRepository) {
        this.auditLogRepository = auditLogRepository;
        this.academicStudentRepository = academicStudentRepository;
    }

    @GetMapping
    public String page(Model model) {
        model.addAttribute("page", "datatable");
        LocalDate today = LocalDate.now(ZONE);
        model.addAttribute("defaultFrom", today.minusDays(6).toString());
        model.addAttribute("defaultTo", today.toString());
        try {
            model.addAttribute("actions", auditLogRepository.findDistinctActions());
        } catch (RuntimeException e) {
            log.warn("Audit log: could not list actions", e);
            model.addAttribute("actions", List.of());
        }
        return "admin/audit-log";
    }

    @GetMapping("/data")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> data(@RequestParam(required = false) String from,
                                                    @RequestParam(required = false) String to,
                                                    @RequestParam(required = false) String action,
                                                    @RequestParam(required = false) String outcome,
                                                    @RequestParam(required = false) String user,
                                                    Model model) {
        Map<String, Object> res = new LinkedHashMap<>();
        try {
            LocalDate today = LocalDate.now(ZONE);
            LocalDate fromDate = from == null || from.isBlank() ? today.minusDays(6) : LocalDate.parse(from);
            LocalDate toDate = to == null || to.isBlank() ? today : LocalDate.parse(to);
            if (toDate.isBefore(fromDate)) {
                res.put("error", "The 'To' date is before the 'From' date.");
                return ResponseEntity.ok(res);
            }
            if (ChronoUnit.DAYS.between(fromDate, toDate) >= MAX_DAYS) {
                res.put("error", "Please choose a range of at most " + MAX_DAYS + " days.");
                return ResponseEntity.ok(res);
            }

            School school = (School) model.getAttribute("school");
            Long schoolId = school != null ? school.getId() : null;
            if (schoolId == null && !isSuperAdmin()) {
                res.put("error", "Unable to resolve your branch. Please log in again.");
                return ResponseEntity.ok(res);
            }

            Date fromTs = Date.from(fromDate.atStartOfDay(ZONE).toInstant());
            Date toTs = Date.from(toDate.plusDays(1).atStartOfDay(ZONE).toInstant()); // whole 'to' day
            List<AuditLog> rows = auditLogRepository.search(schoolId, fromTs, toTs, blankToNull(action),
                    blankToNull(outcome), blankToNull(user), PageRequest.of(0, MAX_ROWS + 1));
            boolean truncated = rows.size() > MAX_ROWS;
            if (truncated) rows = rows.subList(0, MAX_ROWS);

            Map<Long, String> names = studentNames(rows);
            List<Map<String, Object>> out = new ArrayList<>(rows.size());
            for (AuditLog a : rows) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", a.getId());
                m.put("time", a.getCreatedAt());
                m.put("user", a.getUsername());
                m.put("role", a.getUserRole() != null ? a.getUserRole().replace("ROLE_", "") : null);
                m.put("device", a.getDeviceType());
                m.put("ip", a.getIpAddress());
                m.put("session", a.getSessionRef());
                m.put("action", a.getAction());
                m.put("group", groupOf(a.getAction()));
                m.put("record", a.getEntityType() != null ? a.getEntityType() + (a.getEntityId() != null ? " #" + a.getEntityId() : "") : null);
                m.put("student", a.getStudentId() != null ? names.getOrDefault(a.getStudentId(), "#" + a.getStudentId()) : null);
                m.put("outcome", a.getOutcome());
                m.put("reason", a.getReason());
                m.put("userAgent", a.getUserAgent());
                m.put("oldValue", a.getOldValue());
                m.put("newValue", a.getNewValue());
                out.add(m);
            }
            res.put("rows", out);
            res.put("cards", cards(schoolId, fromTs, toTs));
            res.put("truncated", truncated);
            res.put("maxRows", MAX_ROWS);
        } catch (DateTimeParseException e) {
            res.put("error", "Please enter valid dates.");
        } catch (RuntimeException e) {
            log.error("Audit log viewer failed", e);
            res.put("error", "Unable to load the audit log right now.");
        }
        return ResponseEntity.ok(res);
    }

    /** Counts for the whole range (not limited by the action/outcome/user filters or the row cap). */
    private List<Map<String, Object>> cards(Long schoolId, Date from, Date to) {
        Map<String, long[]> byGroup = new LinkedHashMap<>(); // [total, failed]
        for (String[] g : GROUPS) byGroup.put(g[0], new long[2]);
        byGroup.put("OTHER", new long[2]);
        long failedAll = 0;
        for (Object[] r : auditLogRepository.countByActionAndOutcome(schoolId, from, to)) {
            long n = ((Number) r[2]).longValue();
            long[] c = byGroup.get(groupOf((String) r[0]));
            c[0] += n;
            if ("FAILED".equals(r[1])) { c[1] += n; failedAll += n; }
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (String[] g : GROUPS) out.add(card(g[0], g[1], byGroup.get(g[0])));
        if (byGroup.get("OTHER")[0] > 0) out.add(card("OTHER", "Other", byGroup.get("OTHER")));
        out.add(card("FAILED", "Failed attempts", new long[]{failedAll, failedAll}));
        return out;
    }

    private static Map<String, Object> card(String key, String label, long[] c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("key", key);
        m.put("label", label);
        m.put("count", c[0]);
        m.put("failed", c[1]);
        return m;
    }

    private Map<Long, String> studentNames(List<AuditLog> rows) {
        Set<Long> ids = new HashSet<>();
        for (AuditLog a : rows) if (a.getStudentId() != null) ids.add(a.getStudentId());
        Map<Long, String> names = new HashMap<>();
        if (ids.isEmpty()) return names;
        try {
            for (AcademicStudent as : academicStudentRepository.findAllById(ids)) {
                if (as.getStudent() != null) names.put(as.getId(), as.getStudent().getStudentName());
            }
        } catch (RuntimeException e) {
            log.debug("Audit log: student names not resolved", e);
        }
        return names;
    }

    private static boolean isSuperAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> "ROLE_SUPERADMIN".equals(a.getAuthority()));
    }

    private static String blankToNull(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }
}
