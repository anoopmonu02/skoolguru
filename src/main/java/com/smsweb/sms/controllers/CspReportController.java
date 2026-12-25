package com.smsweb.sms.controllers;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Receives Content-Security-Policy violation reports from browsers (see SecurityHeaders) and
 * writes them to the log as "CSP-REPORT ...". Public (the login page reports too) and without
 * CSRF, so it is kept harmless: nothing is stored, each report is cut to 1,000 characters and at
 * most 120 reports a minute are logged across all users.
 */
@RestController
public class CspReportController {

    private static final Logger log = LoggerFactory.getLogger(CspReportController.class);
    private static final int MAX_CHARS = 1000;
    private static final int MAX_PER_MINUTE = 120;

    private final AtomicLong windowStart = new AtomicLong(System.currentTimeMillis());
    private final AtomicInteger countInWindow = new AtomicInteger();

    @PostMapping(value = "/csp-report", consumes = {"application/csp-report", "application/json", "application/reports+json"})
    public ResponseEntity<Void> report(@RequestBody(required = false) String body) {
        long now = System.currentTimeMillis();
        long start = windowStart.get();
        if (now - start > 60_000 && windowStart.compareAndSet(start, now)) {
            int dropped = countInWindow.getAndSet(0) - MAX_PER_MINUTE;
            if (dropped > 0) log.warn("CSP-REPORT {} report(s) not logged in the last minute (limit {})", dropped, MAX_PER_MINUTE);
        }
        if (countInWindow.incrementAndGet() <= MAX_PER_MINUTE && body != null) {
            String text = body.length() > MAX_CHARS ? body.substring(0, MAX_CHARS) + "...(cut)" : body;
            log.warn("CSP-REPORT {}", text.replaceAll("[\\r\\n]+", " "));
        }
        return ResponseEntity.noContent().build();
    }
}
