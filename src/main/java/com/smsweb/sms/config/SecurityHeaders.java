package com.smsweb.sms.config;

import java.util.Locale;

/**
 * Browser security header values for the web chain (see WebSecurityConfig).
 *
 * Content-Security-Policy lists exactly what pages may load. First step (Dec 2026):
 *  - hosts = the CDNs the templates use today (jsDelivr, cdnjs, Google Fonts, Bootstrap/jQuery CDNs
 *    on the password-reset and message-wall pages, Font Awesome kit, Cloudflare Turnstile);
 *  - 'unsafe-inline' is still allowed for scripts and styles, because most pages have inline
 *    <script>/<style> blocks and onclick handlers. Removing it (nonces) is the later, bigger step;
 *  - starts in REPORT-ONLY: the browser blocks nothing and posts each would-be violation to
 *    /csp-report, which writes "CSP-REPORT ..." to the log. Review those lines, add anything
 *    legitimate here, then set CSP_MODE=enforce.
 */
public final class SecurityHeaders {

    private SecurityHeaders() {}

    public enum CspMode {
        OFF, REPORT_ONLY, ENFORCE;

        public static CspMode parse(String v) {
            if (v == null) return REPORT_ONLY;
            return switch (v.trim().toLowerCase(Locale.ROOT)) {
                case "off" -> OFF;
                case "enforce" -> ENFORCE;
                default -> REPORT_ONLY;
            };
        }
    }

    /** Camera stays allowed for this site only (student photo capture); the rest is switched off. */
    public static final String PERMISSIONS_POLICY =
            "camera=(self), microphone=(), geolocation=(), payment=(), usb=(), serial=(), bluetooth=(), "
            + "magnetometer=(), gyroscope=(), accelerometer=()";

    private static final String CDN_SCRIPTS =
            "https://cdn.jsdelivr.net https://cdnjs.cloudflare.com https://code.jquery.com "
            + "https://stackpath.bootstrapcdn.com https://kit.fontawesome.com https://challenges.cloudflare.com";
    private static final String CDN_STYLES =
            "https://cdn.jsdelivr.net https://cdnjs.cloudflare.com https://maxcdn.bootstrapcdn.com "
            + "https://stackpath.bootstrapcdn.com https://fonts.googleapis.com https://ka-f.fontawesome.com";
    private static final String CDN_FONTS =
            "https://fonts.gstatic.com https://cdn.jsdelivr.net https://cdnjs.cloudflare.com "
            + "https://maxcdn.bootstrapcdn.com https://ka-f.fontawesome.com";

    public static String contentSecurityPolicy(String contextPath) {
        String base = contextPath == null ? "" : contextPath.replaceAll("/+$", "");
        return String.join("; ",
                "default-src 'self'",
                "script-src 'self' 'unsafe-inline' " + CDN_SCRIPTS,
                "style-src 'self' 'unsafe-inline' " + CDN_STYLES,
                "font-src 'self' data: " + CDN_FONTS,
                "img-src 'self' data: blob:",
                "media-src 'self' blob:",
                "connect-src 'self' https://ka-f.fontawesome.com https://challenges.cloudflare.com",
                "frame-src 'self' https://challenges.cloudflare.com",
                "worker-src 'self' blob:",
                "object-src 'none'",
                "base-uri 'self'",
                "form-action 'self'",
                "frame-ancestors 'self'",
                "report-uri " + base + "/csp-report");
    }
}
