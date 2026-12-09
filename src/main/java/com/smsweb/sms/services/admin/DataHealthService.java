package com.smsweb.sms.services.admin;

import com.smsweb.sms.dto.DataHealthRowDto;
import com.smsweb.sms.repositories.admin.DataHealthQueryRepository;
import com.smsweb.sms.services.student.FamilyMappingService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * NEW (product differentiator #7, Data Health). One read-only report of the data problems that stop the
 * automations and the parent app from working, for the Active students of one school + session. Each check lists
 * the students it affects and points to the existing screen where they are fixed. Nothing is written.
 *
 * Two queries per report (students, then which families have ever signed in to the app); everything else is
 * worked out in memory, so a school of a few thousand students is one quick page load.
 */
@Service
public class DataHealthService {

    /** One check: what it is, why it matters, where to fix it. Order here = order on the screen. */
    public enum Check {
        MOBILE_MISSING("Mobile 1 missing or wrong", "danger",
                "No 10-digit Mobile 1: no parent-app login, no family account, no notifications.",
                "Edit Student, or Bulk Update > Mobile 1, Mobile 2", "student/update-student-details"),
        MOBILE_SHARED("Same Mobile 1, different father", "warning",
                "One Mobile 1 is used by students with different father names. They become one family in the parent app, so a parent may see another family's child.",
                "Edit Student: correct the father's name or Mobile 1", "student/student"),
        FAMILY_NOT_MAPPED("Not linked to a parent-app family", "warning",
                "Valid Mobile 1, but the student is not linked to its family account (or linked to another number).",
                "Family Mapping > Map / Re-map", "admin/family-mapping"),
        APP_NOT_USED("Parent never signed in to the app", "info",
                "Linked correctly, but nobody from the family has ever signed in, so app notifications do not reach them.",
                "Mobile Users: check the account, share the login with the parent", "admin/mobile-users"),
        FATHER_MISSING("Father's name missing", "warning",
                "Needed on certificates and to tell families apart.",
                "Edit Student", "student/student"),
        AADHAAR_MISSING("Aadhaar number missing", "info",
                "Needed for government returns and certificates.",
                "Edit Aadhaar, or Bulk Update > Aadhar Number", "student/edit-aadhar-detail"),
        PEN_MISSING("PEN number missing", "info",
                "Permanent Education Number (UDISE+).",
                "Bulk Update > PEN Number", "student/update-student-details"),
        APAAR_MISSING("Apaar ID missing", "info",
                "APAAR ID (one nation one student ID).",
                "Bulk Update > Apaar Id", "student/update-student-details");

        private final String title;
        private final String severity;
        private final String why;
        private final String fixLabel;
        private final String fixPath;

        Check(String title, String severity, String why, String fixLabel, String fixPath) {
            this.title = title;
            this.severity = severity;
            this.why = why;
            this.fixLabel = fixLabel;
            this.fixPath = fixPath;
        }
    }

    private final DataHealthQueryRepository repository;

    public DataHealthService(DataHealthQueryRepository repository) {
        this.repository = repository;
    }

    /** The whole report: total students, then per check its description, count and affected rows. */
    @Transactional(readOnly = true)
    public Map<String, Object> report(Long schoolId, Long yearId) {
        List<DataHealthRowDto> rows = repository.findActiveRows(schoolId, yearId);
        Set<Long> familiesWithApp = familiesWithAppSignIn(rows);
        return build(rows, familiesWithApp);
    }

    /** Pure part of the report (no database), so it can be unit-tested directly. */
    static Map<String, Object> build(List<DataHealthRowDto> rows, Set<Long> familiesWithApp) {
        Set<String> sharedMobiles = mobilesSharedByDifferentFathers(rows);

        Map<Check, Predicate<DataHealthRowDto>> rules = new LinkedHashMap<>();
        rules.put(Check.MOBILE_MISSING, r -> !FamilyMappingService.isValidMobile(r.getMobile1()));
        rules.put(Check.MOBILE_SHARED, r -> FamilyMappingService.isValidMobile(r.getMobile1()) && sharedMobiles.contains(r.getMobile1()));
        rules.put(Check.FAMILY_NOT_MAPPED, r -> FamilyMappingService.isValidMobile(r.getMobile1()) && !isMapped(r));
        rules.put(Check.APP_NOT_USED, r -> isMapped(r) && !familiesWithApp.contains(r.getFamilyAccountId()));
        rules.put(Check.FATHER_MISSING, r -> blank(r.getFatherName()));
        rules.put(Check.AADHAAR_MISSING, r -> blank(r.getAadharNo()));
        rules.put(Check.PEN_MISSING, r -> blank(r.getPenNo()));
        rules.put(Check.APAAR_MISSING, r -> blank(r.getApaarId()));

        List<Map<String, Object>> checks = new ArrayList<>();
        Set<Long> studentsWithAnyIssue = new HashSet<>();
        for (Map.Entry<Check, Predicate<DataHealthRowDto>> e : rules.entrySet()) {
            Check c = e.getKey();
            List<Map<String, Object>> affected = new ArrayList<>();
            for (DataHealthRowDto r : rows) {
                if (e.getValue().test(r)) {
                    affected.add(view(r));
                    if (!"info".equals(c.severity)) {
                        studentsWithAnyIssue.add(r.getAcademicStudentId());
                    }
                }
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("key", c.name());
            m.put("title", c.title);
            m.put("severity", c.severity);
            m.put("why", c.why);
            m.put("fixLabel", c.fixLabel);
            m.put("fixPath", c.fixPath);
            m.put("count", affected.size());
            m.put("rows", affected);
            checks.add(m);
        }

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("total", rows.size());
        // Students with at least one problem that breaks something (danger/warning); missing IDs are listed but not counted here.
        report.put("needAttention", studentsWithAnyIssue.size());
        report.put("checks", checks);
        return report;
    }

    /** Same rule as Family Mapping: linked to an ACTIVE family account of exactly this Mobile 1. */
    static boolean isMapped(DataHealthRowDto r) {
        return FamilyMappingService.isValidMobile(r.getMobile1()) && r.getFamilyAccountId() != null
                && "ACTIVE".equalsIgnoreCase(r.getFamilyStatus()) && r.getMobile1().equals(r.getFamilyMobile());
    }

    /** Valid Mobile 1 numbers used by students with two or more different (non-blank) father names. */
    static Set<String> mobilesSharedByDifferentFathers(List<DataHealthRowDto> rows) {
        Map<String, Set<String>> fathersByMobile = new HashMap<>();
        for (DataHealthRowDto r : rows) {
            if (!FamilyMappingService.isValidMobile(r.getMobile1()) || blank(r.getFatherName())) {
                continue;
            }
            fathersByMobile.computeIfAbsent(r.getMobile1(), k -> new LinkedHashSet<>()).add(normalizeName(r.getFatherName()));
        }
        Set<String> shared = new HashSet<>();
        fathersByMobile.forEach((mobile, fathers) -> {
            if (fathers.size() > 1) {
                shared.add(mobile);
            }
        });
        return shared;
    }

    /** "Ram  Kumar", "ram kumar", "RAM KUMAR." are the same father. */
    static String normalizeName(String name) {
        return name == null ? "" : name.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9\\p{L}]+", " ").trim();
    }

    private Set<Long> familiesWithAppSignIn(List<DataHealthRowDto> rows) {
        Set<Long> ids = new HashSet<>();
        for (DataHealthRowDto r : rows) {
            if (isMapped(r)) {
                ids.add(r.getFamilyAccountId());
            }
        }
        if (ids.isEmpty()) {
            return Set.of();
        }
        Set<Long> result = new HashSet<>();
        List<Long> all = new ArrayList<>(ids);
        for (int i = 0; i < all.size(); i += 1000) {          // keep the IN list a sane size
            result.addAll(repository.findFamiliesWithAppSignIn(all.subList(i, Math.min(all.size(), i + 1000))));
        }
        return result;
    }

    private static Map<String, Object> view(DataHealthRowDto r) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("studentUuid", r.getStudentUuid() == null ? null : r.getStudentUuid().toString());
        v.put("studentName", r.getStudentName());
        v.put("fatherName", r.getFatherName());
        v.put("className", join(r.getGradeName(), r.getSectionName()));
        v.put("medium", r.getMediumName());
        v.put("srNo", r.getSrNo());
        v.put("mobile1", r.getMobile1());
        return v;
    }

    private static String join(String grade, String section) {
        if (blank(grade)) return blank(section) ? "" : section;
        return blank(section) ? grade : grade + "-" + section;
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
