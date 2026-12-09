package com.smsweb.sms.services.dues;

import com.smsweb.sms.models.admin.SystemConfig;
import com.smsweb.sms.models.fees.FeeDuesMessage;
import com.smsweb.sms.repositories.admin.SystemConfigRepository;
import com.smsweb.sms.repositories.fees.FeeDuesMessageRepository;
import com.smsweb.sms.services.automation.AutomationScheduleUtil;
import com.smsweb.sms.services.automation.AutomationSettingsService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * NEW (fee dues reminder). Per-school settings in system_config as DUES_<KEY>_<schoolId> (same naming as the other
 * automation settings; no new column), and the editable texts in fee_dues_message (utf8mb4, for Hindi).
 * Off by default: nothing is sent until an admin switches it on for the school.
 */
@Service
public class DuesReminderSettingsService {

    static final String K_ON = "DUES_ON_";
    static final String K_TIME = "DUES_TIME_";
    static final String K_DAYS_BEFORE = "DUES_DAYS_BEFORE_";
    static final String K_ON_DUE = "DUES_ON_DUE_DATE_";
    static final String K_REPEAT = "DUES_REPEAT_DAYS_";
    static final String K_MAX_AFTER = "DUES_MAX_AFTER_";
    static final String K_MIN = "DUES_MIN_AMOUNT_";
    static final String K_LANG = "DUES_LANG_";
    static final String K_THANKS = "DUES_THANKS_ON_";
    static final String K_SUMMARY = "DUES_SUMMARY_ON_";
    static final String K_SUMMARY_TO = "DUES_SUMMARY_TO_";

    /** Job name for AutomationSettingsService.markDone / isDone / markSent. */
    public static final String JOB = "FEE_DUES";

    private static final Set<String> LANGS = Set.of(DuesTexts.LANG_EN, DuesTexts.LANG_HI, DuesTexts.LANG_BY_MEDIUM);

    private final SystemConfigRepository systemConfigRepository;
    private final FeeDuesMessageRepository messageRepository;

    public DuesReminderSettingsService(SystemConfigRepository systemConfigRepository, FeeDuesMessageRepository messageRepository) {
        this.systemConfigRepository = systemConfigRepository;
        this.messageRepository = messageRepository;
    }

    // ── reading ─────────────────────────────────────────────────────────────────────────────────

    public DuesReminderSettings load(Long schoolId) {
        Map<String, String> cfg = new HashMap<>();
        for (SystemConfig c : systemConfigRepository.findAll()) {
            if (c.getConfigName() != null && c.getConfigName().startsWith("DUES_")) {
                cfg.put(c.getConfigName(), c.getConfigValue());
            }
        }
        return fromConfig(cfg, schoolId);
    }

    public static DuesReminderSettings fromConfig(Map<String, String> cfg, Long schoolId) {
        DuesReminderSettings s = new DuesReminderSettings();
        s.setSchoolId(schoolId);
        s.setOn("true".equalsIgnoreCase(cfg.get(K_ON + schoolId)));
        LocalTime t = AutomationScheduleUtil.parseTime(cfg.get(K_TIME + schoolId));
        if (t != null) s.setSendTime(t);
        s.setDaysBefore(num(cfg.get(K_DAYS_BEFORE + schoolId), 3, 0, 15));
        s.setOnDueDate(!"false".equalsIgnoreCase(cfg.get(K_ON_DUE + schoolId)));
        s.setRepeatEveryDays(num(cfg.get(K_REPEAT + schoolId), 7, 0, 31));
        s.setMaxAfter(num(cfg.get(K_MAX_AFTER + schoolId), 4, 0, 10));
        s.setMinAmount(money(cfg.get(K_MIN + schoolId), BigDecimal.ONE));
        String lang = cfg.get(K_LANG + schoolId);
        s.setLanguage(lang != null && LANGS.contains(lang) ? lang : DuesTexts.LANG_EN);
        s.setThanksOn(!"false".equalsIgnoreCase(cfg.get(K_THANKS + schoolId)));
        s.setSummaryOn(!"false".equalsIgnoreCase(cfg.get(K_SUMMARY + schoolId)));
        s.setSummaryRecipients(AutomationSettingsService.splitRecipients(cfg.getOrDefault(K_SUMMARY_TO + schoolId, "")));
        return s;
    }

    /** {kind|lang -> {title, body}}: the saved texts, or the defaults where none is saved. */
    public Map<String, String[]> texts(Long schoolId) {
        Map<String, String[]> out = new LinkedHashMap<>();
        for (String kind : List.of(FeeDuesMessage.KIND_REMINDER, FeeDuesMessage.KIND_THANKS)) {
            for (String lang : List.of(DuesTexts.LANG_EN, DuesTexts.LANG_HI)) {
                out.put(kind + "|" + lang, DuesTexts.defaults(kind, lang));
            }
        }
        if (schoolId != null) {
            for (FeeDuesMessage m : messageRepository.findAllBySchoolId(schoolId)) {
                String k = m.getKind() + "|" + m.getLang();
                if (out.containsKey(k)) out.put(k, new String[]{m.getTitle(), m.getBody()});
            }
        }
        return out;
    }

    // ── writing ─────────────────────────────────────────────────────────────────────────────────

    /** Everything the settings form sends. Strings as typed; checked here. */
    public static class SaveRequest {
        public boolean on;
        public String time;
        public String daysBefore;
        public boolean onDueDate;
        public String repeatEveryDays;
        public String maxAfter;
        public String minAmount;
        public String language;
        public boolean thanksOn;
        public boolean summaryOn;
        public String summaryTo;
        /** kind|lang -> {title, body} */
        public Map<String, String[]> texts = new LinkedHashMap<>();
    }

    /** Saves the school's settings and texts; returns an error message, or null when saved. */
    @Transactional
    public String save(Long schoolId, SaveRequest r) {
        if (schoolId == null) return "No school is linked to your login, so these settings can't be saved.";
        LocalTime time = AutomationScheduleUtil.parseTime(r.time);
        if (time == null) return "Please pick a valid send time.";
        Integer before = parse(r.daysBefore, 0, 15);
        if (before == null) return "Days before the due date must be a whole number from 0 to 15.";
        Integer repeat = parse(r.repeatEveryDays, 0, 31);
        if (repeat == null) return "Repeat every must be a whole number of days from 0 to 31.";
        Integer max = parse(r.maxAfter, 0, 10);
        if (max == null) return "Reminders after the due date must be a whole number from 0 to 10.";
        BigDecimal min = money(r.minAmount, null);
        if (min == null || min.signum() < 0 || min.compareTo(new BigDecimal("100000")) > 0) {
            return "Minimum dues must be an amount from 0 to 100000.";
        }
        if (r.language == null || !LANGS.contains(r.language)) return "Please choose a message language.";
        String recipientsError = AutomationSettingsService.validateRecipients(r.summaryTo);
        if (recipientsError != null) return recipientsError;
        if (r.on && !r.onDueDate && before == 0 && (repeat == 0 || max == 0)) {
            return "With these numbers no reminder would ever be sent. Switch on at least one of: before, on, or after the due date.";
        }
        for (Map.Entry<String, String[]> e : r.texts.entrySet()) {
            String[] tb = e.getValue();
            String title = tb == null || tb[0] == null ? "" : tb[0].trim();
            String body = tb == null || tb[1] == null ? "" : tb[1].trim();
            if (title.isEmpty() || body.isEmpty()) return "Every message needs a title and a text.";
            if (title.length() > 100) return "A title can have at most 100 characters.";
            if (body.length() > 500) return "A message can have at most 500 characters.";
        }

        String who = "school " + schoolId;
        upsert(K_ON + schoolId, String.valueOf(r.on), "Fee dues reminder on/off, " + who + ".", schoolId);
        upsert(K_TIME + schoolId, time.toString(), "Fee dues reminder send time, " + who + ".", schoolId);
        upsert(K_DAYS_BEFORE + schoolId, String.valueOf(before), "Fee dues reminder: days before the due date (0 = none), " + who + ".", schoolId);
        upsert(K_ON_DUE + schoolId, String.valueOf(r.onDueDate), "Fee dues reminder on the due date, " + who + ".", schoolId);
        upsert(K_REPEAT + schoolId, String.valueOf(repeat), "Fee dues reminder: repeat every N days after the due date (0 = none), " + who + ".", schoolId);
        upsert(K_MAX_AFTER + schoolId, String.valueOf(max), "Fee dues reminder: at most N reminders after the due date, " + who + ".", schoolId);
        upsert(K_MIN + schoolId, min.toPlainString(), "Fee dues reminder: only when dues are at least this amount, " + who + ".", schoolId);
        upsert(K_LANG + schoolId, r.language, "Fee dues reminder language (EN, HI, MEDIUM = by student's medium), " + who + ".", schoolId);
        upsert(K_THANKS + schoolId, String.valueOf(r.thanksOn), "Fee dues thank-you push when dues are cleared, " + who + ".", schoolId);
        upsert(K_SUMMARY + schoolId, String.valueOf(r.summaryOn), "Fee dues daily summary email to admin, " + who + ".", schoolId);
        upsert(K_SUMMARY_TO + schoolId, String.join(", ", AutomationSettingsService.splitRecipients(r.summaryTo)),
                "Fee dues summary email receivers, " + who + ".", schoolId);

        for (Map.Entry<String, String[]> e : r.texts.entrySet()) {
            String[] parts = e.getKey().split("\\|");
            if (parts.length != 2) continue;
            FeeDuesMessage m = messageRepository.findBySchoolIdAndKindAndLang(schoolId, parts[0], parts[1]).orElseGet(() -> {
                FeeDuesMessage n = new FeeDuesMessage();
                n.setSchoolId(schoolId);
                n.setKind(parts[0]);
                n.setLang(parts[1]);
                return n;
            });
            m.setTitle(e.getValue()[0].trim());
            m.setBody(e.getValue()[1].trim());
            messageRepository.save(m);
        }
        return null;
    }

    private void upsert(String key, String value, String description, Long schoolId) {
        SystemConfig config = systemConfigRepository.findByConfigName(key).orElseGet(() -> {
            SystemConfig c = new SystemConfig();
            c.setConfigName(key);
            return c;
        });
        config.setConfigValue(value == null ? "" : value);
        config.setDescription(description.length() > 500 ? description.substring(0, 500) : description);
        config.setSchoolIds(String.valueOf(schoolId));
        systemConfigRepository.save(config);
    }

    // ── helpers ─────────────────────────────────────────────────────────────────────────────────

    static int num(String v, int fallback, int min, int max) {
        Integer n = parse(v, min, max);
        return n == null ? fallback : n;
    }

    static Integer parse(String v, int min, int max) {
        if (v == null) return null;
        try {
            int n = Integer.parseInt(v.trim());
            return n < min || n > max ? null : n;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static BigDecimal money(String v, BigDecimal fallback) {
        if (v == null || v.isBlank()) return fallback;
        try {
            return new BigDecimal(v.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
