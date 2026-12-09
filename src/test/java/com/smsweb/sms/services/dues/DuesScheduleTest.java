package com.smsweb.sms.services.dues;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DuesScheduleTest {

    private static final DuesSchedule.DueMonth APRIL = new DuesSchedule.DueMonth(4L, "April", LocalDate.of(2026, 4, 10));
    private static final DuesSchedule.DueMonth MAY = new DuesSchedule.DueMonth(5L, "May", LocalDate.of(2026, 5, 10));

    private static DuesReminderSettings defaults() {
        return new DuesReminderSettings();   // 3 before, on due date, every 7 days, max 4
    }

    private static DuesSchedule.Target at(LocalDate d, DuesReminderSettings s) {
        return DuesSchedule.targetFor(d, List.of(APRIL, MAY), s).orElse(null);
    }

    @Test
    void defaultScheduleDays() {
        DuesReminderSettings s = defaults();
        assertEquals(DuesSchedule.Kind.BEFORE, at(LocalDate.of(2026, 4, 7), s).kind());
        assertEquals(DuesSchedule.Kind.ON_DUE_DATE, at(LocalDate.of(2026, 4, 10), s).kind());
        DuesSchedule.Target t = at(LocalDate.of(2026, 4, 17), s);
        assertEquals(DuesSchedule.Kind.AFTER, t.kind());
        assertEquals(1, t.repeatNo());
        assertEquals(4, at(LocalDate.of(2026, 5, 8), s).repeatNo());       // 28 days after 10 April = 4th repeat
        assertNull(at(LocalDate.of(2026, 4, 8), s));                         // not a reminder day
        assertNull(at(LocalDate.of(2026, 5, 15), s));
    }

    @Test
    void laterMonthWinsWhenTwoMatch() {
        DuesReminderSettings s = defaults();
        // 7 May: 3 days before May AND 27 days after April (not a multiple of 7) -> May
        assertEquals("May", at(LocalDate.of(2026, 5, 7), s).month().monthName());
        s.setRepeatEveryDays(9);
        s.setMaxAfter(10);
        // 7 May is 27 days after April (3 x 9) and 3 days before May: the later due date wins
        assertEquals("May", at(LocalDate.of(2026, 5, 7), s).month().monthName());
    }

    @Test
    void switchedOffParts() {
        DuesReminderSettings s = defaults();
        s.setDaysBefore(0);
        s.setOnDueDate(false);
        s.setMaxAfter(0);
        assertNull(at(LocalDate.of(2026, 4, 7), s));
        assertNull(at(LocalDate.of(2026, 4, 10), s));
        assertNull(at(LocalDate.of(2026, 4, 17), s));
        assertEquals(0, DuesSchedule.maxPerMonth(s));
        assertEquals(6, DuesSchedule.maxPerMonth(defaults()));
    }

    @Test
    void textsAndLanguage() {
        assertEquals("1,25,000", DuesTexts.indian(new BigDecimal("125000")));
        assertEquals("950", DuesTexts.indian(new BigDecimal("950.00")));
        assertEquals("1,250.50", DuesTexts.indian(new BigDecimal("1250.5")));
        assertEquals("12,34,56,789", DuesTexts.indian(new BigDecimal("123456789")));
        String body = DuesTexts.fill("Rs {amount} for {student} up to {month}, by {duedate} - {school}", "Asha", new BigDecimal("2500"),
                "May", LocalDate.of(2026, 5, 10), "Branch A");
        assertEquals("Rs 2,500 for Asha up to May, by 10-05-2026 - Branch A", body);
        assertEquals(DuesTexts.LANG_HI, DuesTexts.languageFor("MEDIUM", "Hindi Medium"));
        assertEquals(DuesTexts.LANG_EN, DuesTexts.languageFor("MEDIUM", "English"));
        assertEquals(DuesTexts.LANG_HI, DuesTexts.languageFor("HI", "English"));
        assertEquals(DuesTexts.LANG_EN, DuesTexts.languageFor("EN", "Hindi"));
        assertTrue(DuesTexts.defaults("REMINDER", "HI")[1].contains("{amount}"));
    }

    @Test
    void settingsReadSafely() {
        java.util.Map<String, String> cfg = new java.util.HashMap<>();
        cfg.put("DUES_ON_5", "true");
        cfg.put("DUES_DAYS_BEFORE_5", "99");          // out of range -> default
        cfg.put("DUES_REPEAT_DAYS_5", "abc");         // garbage -> default
        cfg.put("DUES_LANG_5", "FR");                 // unknown -> EN
        cfg.put("DUES_ON_DUE_DATE_5", "false");
        DuesReminderSettings s = DuesReminderSettingsService.fromConfig(cfg, 5L);
        assertTrue(s.isOn());
        assertEquals(3, s.getDaysBefore());
        assertEquals(7, s.getRepeatEveryDays());
        assertEquals("EN", s.getLanguage());
        assertFalse(s.isOnDueDate());
        assertFalse(DuesReminderSettingsService.fromConfig(cfg, 6L).isOn());   // other school untouched
        assertEquals(java.util.Set.of(5L), DuesReminderJobRunner.enabledSchools(cfg));   // DUES_ON_DUE_DATE_5 is not a school
    }
}
