package com.smsweb.sms.exceptions;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SafeErrorMessagesTest {

    @Test
    void technicalTextIsReplacedWithAReference() {
        String[] technical = {
                "could not execute statement [Duplicate entry 'Hindi-4' for key 'medium.UK_abc'] [insert into medium (name) values (?)]",
                "org.hibernate.LazyInitializationException: failed to lazily initialize a collection",
                "Cannot invoke \"com.smsweb.sms.models.admin.School.getId()\" because \"school\" is null",
                "For input string: \"abc\"",
                "No value present",
                "Error: null",
                "Index 3 out of bounds for length 2",
                "Unknown column 'aadhar_no' in 'field list'",
                "java.lang.NullPointerException",
                "Lock wait timeout exceeded; try restarting transaction",
        };
        for (String t : technical) {
            String out = SafeErrorMessages.clean(t, "test");
            assertNotEquals(t, out, t);
            assertTrue(out.contains("ERR-"), out);
            assertFalse(out.toLowerCase().contains("insert into") || out.contains("org.") || out.contains("aadhar_no"), out);
        }
    }

    @Test
    void normalUserMessagesAreUntouched() {
        String[] normal = {
                "Fee for April, May has already been submitted for this student. Please refresh the page and try again.",
                "Receipt not found.",
                "Please select a month from the list where fees are pending.",
                "Duplicate entry '2026-27' for Academic Year.",
                "Contact the school at office@school.org.in for help.",
                "Balance amount must be zero when submitting the last month of the session. Please pay the full amount.",
                "Fee not saved: the amounts on the screen do not match the school's fee settings (Total: screen ₹1800.00, system ₹2100.00).",
                "Please update the receipt prefix settings first.",
        };
        for (String n : normal) assertEquals(n, SafeErrorMessages.clean(n, "test"), n);
    }

    @Test
    void readableFirstSentenceIsKept() {
        String out = SafeErrorMessages.clean("Duplicate entry for: Hindi. could not execute statement; SQL [n/a]; constraint [uk_medium]", "test");
        assertTrue(out.startsWith("Duplicate entry for: Hindi. (Reference: ERR-"), out);
    }

    @Test
    void uploadPrefixIsKept() {
        assertTrue(SafeErrorMessages.clean("error#####java.lang.IllegalStateException: boom", "test").startsWith("error#####Something went wrong"));
    }

    @Test
    void jsonMapsAreCleanedOnlyOnErrorKeys() {
        Map<String, Object> body = new HashMap<>();
        body.put("error", "org.springframework.dao.DataIntegrityViolationException: x");
        body.put("studentName", "org.springframework student"); // not an error key: untouched
        Object out = new SafeErrorResponseAdvice().beforeBodyWrite(body, null, null, null,
                new org.springframework.http.server.ServletServerHttpRequest(new org.springframework.mock.web.MockHttpServletRequest("GET", "/x")), null);
        @SuppressWarnings("unchecked") Map<String, Object> m = (Map<String, Object>) out;
        assertTrue(((String) m.get("error")).contains("ERR-"));
        assertEquals("org.springframework student", m.get("studentName"));
        assertTrue(SafeErrorResponseAdvice.isErrorKey("Paid_Month_Error"));
        assertTrue(SafeErrorResponseAdvice.isErrorKey("fee_submission_not_allowed"));
        assertFalse(SafeErrorResponseAdvice.isErrorKey("studentName"));
    }
}
