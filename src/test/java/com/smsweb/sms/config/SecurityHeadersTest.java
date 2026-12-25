package com.smsweb.sms.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SecurityHeadersTest {

    @Test
    void policyReportsUnderTheContextPathAndLocksDownTheBasics() {
        String csp = SecurityHeaders.contentSecurityPolicy("/sms/");
        assertTrue(csp.contains("report-uri /sms/csp-report"), csp);
        assertTrue(csp.contains("default-src 'self'"));
        assertTrue(csp.contains("object-src 'none'"));
        assertTrue(csp.contains("form-action 'self'"));
        assertTrue(csp.contains("https://challenges.cloudflare.com"), "Turnstile on the login page");
        assertTrue(SecurityHeaders.contentSecurityPolicy("").contains("report-uri /csp-report"));
    }

    @Test
    void cameraStaysAllowedForStudentPhotos() {
        assertTrue(SecurityHeaders.PERMISSIONS_POLICY.contains("camera=(self)"));
        assertTrue(SecurityHeaders.PERMISSIONS_POLICY.contains("microphone=()"));
    }

    @Test
    void modeDefaultsToReportOnly() {
        assertEquals(SecurityHeaders.CspMode.REPORT_ONLY, SecurityHeaders.CspMode.parse(null));
        assertEquals(SecurityHeaders.CspMode.REPORT_ONLY, SecurityHeaders.CspMode.parse("typo"));
        assertEquals(SecurityHeaders.CspMode.ENFORCE, SecurityHeaders.CspMode.parse(" Enforce "));
        assertEquals(SecurityHeaders.CspMode.OFF, SecurityHeaders.CspMode.parse("off"));
    }
}
