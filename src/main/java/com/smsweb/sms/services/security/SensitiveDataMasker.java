package com.smsweb.sms.services.security;

import com.smsweb.sms.models.permission.AccessType;
import com.smsweb.sms.services.permission.PermissionService;
import org.springframework.stereotype.Component;

/**
 * Decides, on the SERVER, whether the current web user receives a sensitive value in full
 * or masked. Because the browser only ever gets what this class returns, the masking holds
 * on screen, behind the eye icon, in F12 and in every Excel/CSV/PDF export.
 *
 * Full values: users with VIEW on screen {@link #SCREEN_KEY} ("View Sensitive Student Data").
 * Admin and Super Admin always pass (PermissionService lets them through every check).
 * Everyone else - and background jobs with no logged-in user - get masked values.
 *
 * Covered fields: Aadhaar, APAAR ID, bank account number, email. Mobile numbers and PEN are
 * deliberately NOT masked here (decision 10 Dec 2026: the browser masks them on screen and
 * exports them in full).
 *
 * Edit screens: a masked value posted back unchanged means "keep what is saved" - use
 * {@link #keepIfUnchanged(String, String)} in every save path that receives these fields.
 *
 * Also usable from Thymeleaf: ${@sensitiveDataMasker.aadhaar(student.aadharNo)}.
 */
@Component("sensitiveDataMasker")
public class SensitiveDataMasker {

    public static final String SCREEN_KEY = "STUDENT_SENSITIVE_DATA";

    private final PermissionService permissionService;

    public SensitiveDataMasker(PermissionService permissionService) {
        this.permissionService = permissionService;
    }

    /** True when the current user may see and export full values. Never throws. */
    public boolean canViewFull() {
        try {
            return permissionService.hasAccess(SCREEN_KEY, AccessType.VIEW);
        } catch (RuntimeException e) {
            return false; // no logged-in web user (scheduler, mobile API, ...)
        }
    }

    // ── Value for the current user ───────────────────────────────────────────

    public String aadhaar(String v)  { return canViewFull() ? nvl(v) : maskAadhaar(v); }
    public String apaar(String v)    { return canViewFull() ? nvl(v) : maskKeepLast4(v); }
    public String account(String v)  { return canViewFull() ? nvl(v) : maskKeepLast4(v); }
    public String email(String v)    { return canViewFull() ? nvl(v) : maskEmail(v); }
    /** PEN is stored plain; masked on screen for users without the sensitive-data permission. */
    public String pen(String v)      { return canViewFull() ? nvl(v) : maskKeepLast4(v); }

    /**
     * Save paths: when the value posted back is exactly what a masked user was shown
     * (aadhaar/apaar/account/email mask of the saved value), return the saved value;
     * otherwise return the posted value. So an untouched masked box never overwrites data.
     */
    public String keepIfUnchanged(String posted, String saved) {
        if (posted == null || saved == null || saved.isBlank()) return posted;
        String p = posted.trim();
        if (p.equals(maskAadhaar(saved)) || p.equals(maskKeepLast4(saved)) || p.equals(maskEmail(saved))) {
            return saved;
        }
        return posted;
    }

    /** True when the text looks like one of our masks (contains X or *). */
    public static boolean looksMasked(String v) {
        return v != null && (v.indexOf('X') >= 0 || v.indexOf('*') >= 0);
    }

    // ── For page templates (Thymeleaf restricted mode forbids T(...) and @bean in some attributes) ──

    /** Masked value for an edit-box placeholder, e.g. "XXXX XXXX 1234 (type to replace)"; "" when empty. */
    public String hintAadhaar(String v) { return hint(maskAadhaar(v)); }
    public String hintApaar(String v)   { return hint(maskKeepLast4(v)); }
    public String hintEmail(String v)   { return hint(maskEmail(v)); }

    private static String hint(String masked) {
        return masked == null || masked.isEmpty() ? "" : masked + " (type to replace)";
    }

    // ── Mask formats (static, no permission check) ───────────────────────────

    /** 123412341234 -> "XXXX XXXX 1234". */
    public static String maskAadhaar(String v) {
        String d = nvl(v).replaceAll("\\s+", "");
        if (d.isEmpty()) return "";
        if (d.length() <= 4) return "XXXX";
        return d.length() == 12 ? "XXXX XXXX " + d.substring(8) : maskKeepLast4(d);
    }

    /** Everything but the last 4 characters becomes X: 1234567890 -> "XXXXXX7890". */
    public static String maskKeepLast4(String v) {
        String d = nvl(v).trim();
        if (d.isEmpty()) return "";
        if (d.length() <= 4) return "XXXX";
        return "X".repeat(d.length() - 4) + d.substring(d.length() - 4);
    }

    /** anoop.kumar@gmail.com -> "an***@gmail.com"; a@x.com -> "a***@x.com". */
    public static String maskEmail(String v) {
        String e = nvl(v).trim();
        if (e.isEmpty()) return "";
        int at = e.indexOf('@');
        if (at <= 0) return "***";
        return e.substring(0, Math.min(2, at)) + "***" + e.substring(at);
    }

    private static String nvl(String v) { return v == null ? "" : v; }
}
