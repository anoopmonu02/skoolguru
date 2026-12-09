package com.smsweb.sms.services.dues;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

/**
 * NEW (fee dues reminder). Pure date rules, no database: is today a reminder day, and for which month?
 *
 * For each month with a due date (Fee Date): a reminder goes {@code daysBefore} days before it (0 = none), on the
 * due date itself (if switched on), and then every {@code repeatEveryDays} days after it, at most
 * {@code maxAfter} times (0 = none). When several months match today, the one with the latest due date wins:
 * its dues already include every earlier unpaid month.
 */
public final class DuesSchedule {

    public enum Kind { BEFORE, ON_DUE_DATE, AFTER, MANUAL }

    /** One month of the session that has a due date. */
    public record DueMonth(Long monthId, String monthName, LocalDate dueDate) {}

    /** What to send today: the month, why (before / on / after the due date) and which repeat (AFTER only). */
    public record Target(DueMonth month, Kind kind, int repeatNo) {}

    private DuesSchedule() {
    }

    public static Optional<Target> targetFor(LocalDate today, List<DueMonth> months, DuesReminderSettings s) {
        Target best = null;
        if (today == null || months == null) {
            return Optional.empty();
        }
        for (DueMonth m : months) {
            if (m == null || m.dueDate() == null || m.monthId() == null) {
                continue;
            }
            Target t = match(today, m, s);
            if (t != null && (best == null || m.dueDate().isAfter(best.month().dueDate()))) {
                best = t;
            }
        }
        return Optional.ofNullable(best);
    }

    static Target match(LocalDate today, DueMonth m, DuesReminderSettings s) {
        long d = ChronoUnit.DAYS.between(m.dueDate(), today);   // negative = before the due date
        if (s.getDaysBefore() > 0 && d == -s.getDaysBefore()) {
            return new Target(m, Kind.BEFORE, 0);
        }
        if (s.isOnDueDate() && d == 0) {
            return new Target(m, Kind.ON_DUE_DATE, 0);
        }
        if (s.getRepeatEveryDays() > 0 && s.getMaxAfter() > 0 && d > 0 && d % s.getRepeatEveryDays() == 0) {
            long n = d / s.getRepeatEveryDays();
            if (n <= s.getMaxAfter()) {
                return new Target(m, Kind.AFTER, (int) n);
            }
        }
        return null;
    }

    /** The most reminders one student can get for one month with these settings (stops runaway repeats). */
    public static int maxPerMonth(DuesReminderSettings s) {
        return (s.getDaysBefore() > 0 ? 1 : 0) + (s.isOnDueDate() ? 1 : 0)
                + (s.getRepeatEveryDays() > 0 ? s.getMaxAfter() : 0);
    }
}
