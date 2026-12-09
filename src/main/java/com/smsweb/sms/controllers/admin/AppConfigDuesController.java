package com.smsweb.sms.controllers.admin;

import com.smsweb.sms.models.admin.School;
import com.smsweb.sms.models.fees.FeeDuesMessage;
import com.smsweb.sms.services.automation.AutomationSettingsService;
import com.smsweb.sms.services.dues.DuesReminderService;
import com.smsweb.sms.services.dues.DuesReminderSettings;
import com.smsweb.sms.services.dues.DuesReminderSettingsService;
import com.smsweb.sms.services.dues.DuesSchedule;
import com.smsweb.sms.services.dues.DuesTexts;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * NEW: App Config > Fee Reminders tab (fee dues reminder autopilot). Admin and Super Admin only, like the rest of
 * App Config. The school always comes from the login session.
 */
@RestController
@RequestMapping("/admin/app-config/dues")
@PreAuthorize("hasAnyRole('ROLE_ADMIN','ROLE_SUPERADMIN')")
public class AppConfigDuesController {

    private static final Logger log = LoggerFactory.getLogger(AppConfigDuesController.class);

    private final DuesReminderSettingsService settingsService;
    private final DuesReminderService reminderService;
    private final AutomationSettingsService automationSettings;

    public AppConfigDuesController(DuesReminderSettingsService settingsService, DuesReminderService reminderService,
                                   AutomationSettingsService automationSettings) {
        this.settingsService = settingsService;
        this.reminderService = reminderService;
        this.automationSettings = automationSettings;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> get(HttpSession session) {
        Long schoolId = schoolId(session);
        if (schoolId == null) return fail(HttpStatus.BAD_REQUEST, "No school is linked to your login.");
        DuesReminderSettings s = settingsService.load(schoolId);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("on", s.isOn());
        m.put("time", s.getSendTime().toString());
        m.put("daysBefore", s.getDaysBefore());
        m.put("onDueDate", s.isOnDueDate());
        m.put("repeatEveryDays", s.getRepeatEveryDays());
        m.put("maxAfter", s.getMaxAfter());
        m.put("minAmount", s.getMinAmount().stripTrailingZeros().toPlainString());
        m.put("language", s.getLanguage());
        m.put("thanksOn", s.isThanksOn());
        m.put("summaryOn", s.isSummaryOn());
        m.put("summaryTo", String.join(", ", s.getSummaryRecipients()));
        m.put("accountReady", automationSettings.load(schoolId).isAccountReady());
        m.put("lastSent", automationSettings.lastSent(automationSettings.snapshot(), DuesReminderSettingsService.JOB, schoolId));
        Map<String, Object> texts = new LinkedHashMap<>();
        settingsService.texts(schoolId).forEach((k, v) -> texts.put(k, List.of(v[0], v[1])));
        m.put("texts", texts);
        m.put("placeholders", List.of(DuesTexts.PLACEHOLDERS));
        List<Map<String, Object>> months = new ArrayList<>();
        for (DuesSchedule.DueMonth dm : reminderService.dueMonths(schoolId)) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("monthId", dm.monthId());
            row.put("month", dm.monthName());
            row.put("dueDate", dm.dueDate().toString());
            List<String> days = new ArrayList<>();
            if (s.getDaysBefore() > 0) days.add(dm.dueDate().minusDays(s.getDaysBefore()).toString());
            if (s.isOnDueDate()) days.add(dm.dueDate().toString());
            if (s.getRepeatEveryDays() > 0) {
                for (int i = 1; i <= s.getMaxAfter(); i++) days.add(dm.dueDate().plusDays((long) i * s.getRepeatEveryDays()).toString());
            }
            row.put("reminderDays", days);
            months.add(row);
        }
        m.put("dueMonths", months);
        return ResponseEntity.ok(m);
    }

    @PostMapping("/save")
    public ResponseEntity<Map<String, Object>> save(@RequestParam(defaultValue = "false") boolean on,
                                                    @RequestParam String time,
                                                    @RequestParam String daysBefore,
                                                    @RequestParam(defaultValue = "false") boolean onDueDate,
                                                    @RequestParam String repeatEveryDays,
                                                    @RequestParam String maxAfter,
                                                    @RequestParam String minAmount,
                                                    @RequestParam String language,
                                                    @RequestParam(defaultValue = "false") boolean thanksOn,
                                                    @RequestParam(defaultValue = "false") boolean summaryOn,
                                                    @RequestParam(required = false) String summaryTo,
                                                    @RequestParam Map<String, String> all,
                                                    HttpSession session) {
        Long schoolId = schoolId(session);
        if (schoolId == null) return fail(HttpStatus.BAD_REQUEST, "No school is linked to your login.");
        DuesReminderSettingsService.SaveRequest r = new DuesReminderSettingsService.SaveRequest();
        r.on = on;
        r.time = time;
        r.daysBefore = daysBefore;
        r.onDueDate = onDueDate;
        r.repeatEveryDays = repeatEveryDays;
        r.maxAfter = maxAfter;
        r.minAmount = minAmount;
        r.language = language;
        r.thanksOn = thanksOn;
        r.summaryOn = summaryOn;
        r.summaryTo = summaryTo;
        for (String kind : List.of(FeeDuesMessage.KIND_REMINDER, FeeDuesMessage.KIND_THANKS)) {
            for (String lang : List.of(DuesTexts.LANG_EN, DuesTexts.LANG_HI)) {
                String title = all.get("title_" + kind + "_" + lang);
                String body = all.get("body_" + kind + "_" + lang);
                if (title != null || body != null) r.texts.put(kind + "|" + lang, new String[]{title, body});
            }
        }
        try {
            String error = settingsService.save(schoolId, r);
            if (error != null) return fail(HttpStatus.BAD_REQUEST, error);
            log.info("Fee dues reminder settings saved: school={} on={}", schoolId, on);
            return ok(on ? "Saved. Reminders go out automatically at " + time + " on the reminder days." : "Saved. Automatic reminders are off.");
        } catch (Exception e) {
            log.error("Fee dues settings save failed for school {}", schoolId, e);
            return fail(HttpStatus.INTERNAL_SERVER_ERROR, "Could not save - please try again.");
        }
    }

    /** Dry run: who would get a reminder on that date (default today), or for a chosen month. Sends nothing. */
    @PostMapping("/preview")
    public ResponseEntity<Map<String, Object>> preview(@RequestParam(required = false) String date,
                                                       @RequestParam(required = false) Long monthId,
                                                       HttpSession session) {
        Long schoolId = schoolId(session);
        if (schoolId == null) return fail(HttpStatus.BAD_REQUEST, "No school is linked to your login.");
        LocalDate day;
        try {
            day = date == null || date.isBlank() ? LocalDate.now() : LocalDate.parse(date);
        } catch (DateTimeParseException e) {
            return fail(HttpStatus.BAD_REQUEST, "Please pick a valid date.");
        }
        try {
            Map<String, Object> r = reminderService.run(schoolId, day, DuesReminderService.Mode.PREVIEW, monthId);
            r.put("success", true);
            return ResponseEntity.ok(r);
        } catch (Exception e) {
            log.error("Fee dues preview failed for school {}", schoolId, e);
            return fail(HttpStatus.INTERNAL_SERVER_ERROR, "Could not prepare the preview - please try again.");
        }
    }

    /** Sends today's reminders now (or for a chosen month). Same one-per-student-per-day rule as the automatic run. */
    @PostMapping("/send-now")
    public ResponseEntity<Map<String, Object>> sendNow(@RequestParam(required = false) Long monthId, HttpSession session) {
        Long schoolId = schoolId(session);
        if (schoolId == null) return fail(HttpStatus.BAD_REQUEST, "No school is linked to your login.");
        try {
            Map<String, Object> r = reminderService.run(schoolId, LocalDate.now(), DuesReminderService.Mode.SEND_NOW, monthId);
            r.put("success", true);
            r.put("message", "Sent " + r.get("reminded") + " reminder(s)" + (Integer.valueOf(0).equals(r.get("thanked")) ? "." : " and " + r.get("thanked") + " thank-you message(s)."));
            log.info("Fee dues send-now: school={} month={} reminded={}", schoolId, r.get("month"), r.get("reminded"));
            return ResponseEntity.ok(r);
        } catch (Exception e) {
            log.error("Fee dues send-now failed for school {}", schoolId, e);
            return fail(HttpStatus.INTERNAL_SERVER_ERROR, "Could not send - please try again.");
        }
    }

    private static Long schoolId(HttpSession session) {
        Object s = session.getAttribute("school");
        return s instanceof School school ? school.getId() : null;
    }

    private static ResponseEntity<Map<String, Object>> ok(String message) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("success", true);
        m.put("message", message);
        return ResponseEntity.ok(m);
    }

    private static ResponseEntity<Map<String, Object>> fail(HttpStatus status, String message) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("success", false);
        m.put("error", message);
        return ResponseEntity.status(status).body(m);
    }
}
