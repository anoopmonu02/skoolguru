package com.smsweb.sms.services.dues;

import com.smsweb.sms.models.admin.AcademicYear;
import com.smsweb.sms.models.admin.FeeDate;
import com.smsweb.sms.models.admin.School;
import com.smsweb.sms.models.fees.FeeDuesMessage;
import com.smsweb.sms.models.fees.FeeDuesReminderLog;
import com.smsweb.sms.models.student.AcademicStudent;
import com.smsweb.sms.repositories.admin.FeedateRepository;
import com.smsweb.sms.repositories.admin.SchoolRepository;
import com.smsweb.sms.repositories.fees.FeeDuesReminderLogRepository;
import com.smsweb.sms.repositories.student.AcademicStudentRepository;
import com.smsweb.sms.services.admin.AcademicyearService;
import com.smsweb.sms.services.automation.AutomationMailService;
import com.smsweb.sms.services.automation.AutomationSettings;
import com.smsweb.sms.services.automation.AutomationSettingsService;
import com.smsweb.sms.services.fees.FeeSubmissionService;
import com.smsweb.sms.services.mobile.PushNotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * NEW (product differentiator #1, fee dues reminder autopilot). Sends the parent-app push reminders for unpaid
 * fees of one school, the "all dues clear" thank-you, and the admin summary email.
 *
 * Amounts always come from the existing Fee Reminder calculator (FeeSubmissionService.calculateFeeReminder),
 * called class by class, so the automatic reminder says exactly what the Fee Reminder screen shows: months up to
 * the reminded month, previous balance, late fine, discount, months paid at a previous branch.
 *
 * Safe by design: one push per student per day at most (fee_dues_reminder_log), a per-month cap on repeats,
 * PREVIEW never sends or writes, a failing class or student is logged and skipped without stopping the others.
 */
@Service
public class DuesReminderService {

    public enum Mode { SCHEDULED, PREVIEW, SEND_NOW }

    private static final Logger log = LoggerFactory.getLogger(DuesReminderService.class);
    private static final int THANKS_LOOKBACK_DAYS = 60;
    private static final int PREVIEW_ROWS = 300;

    private final DuesReminderSettingsService settingsService;
    private final AutomationSettingsService automationSettings;
    private final AutomationMailService mailService;
    private final FeeSubmissionService feeSubmissionService;
    private final FeedateRepository feedateRepository;
    private final AcademicyearService academicyearService;
    private final SchoolRepository schoolRepository;
    private final AcademicStudentRepository academicStudentRepository;
    private final FeeDuesReminderLogRepository logRepository;
    private final PushNotificationService pushService;
    private final TransactionTemplate readTx;
    private final TransactionTemplate writeTx;

    public DuesReminderService(DuesReminderSettingsService settingsService, AutomationSettingsService automationSettings,
                               AutomationMailService mailService, FeeSubmissionService feeSubmissionService,
                               FeedateRepository feedateRepository, AcademicyearService academicyearService,
                               SchoolRepository schoolRepository, AcademicStudentRepository academicStudentRepository,
                               FeeDuesReminderLogRepository logRepository, PushNotificationService pushService,
                               PlatformTransactionManager txManager) {
        this.settingsService = settingsService;
        this.automationSettings = automationSettings;
        this.mailService = mailService;
        this.feeSubmissionService = feeSubmissionService;
        this.feedateRepository = feedateRepository;
        this.academicyearService = academicyearService;
        this.schoolRepository = schoolRepository;
        this.academicStudentRepository = academicStudentRepository;
        this.logRepository = logRepository;
        this.pushService = pushService;
        this.readTx = new TransactionTemplate(txManager);
        this.readTx.setReadOnly(true);
        this.writeTx = new TransactionTemplate(txManager);
    }

    /** One student who owes money (values copied out of the persistence context). */
    record Owing(Long academicStudentId, String name, String className, String mediumName, BigDecimal amount) {}

    /** The due months of the school's current session, from Fee Date. */
    public List<DuesSchedule.DueMonth> dueMonths(Long schoolId) {
        AcademicYear year = academicyearService.getCurrentAcademicYear(schoolId);
        if (year == null) return List.of();
        List<DuesSchedule.DueMonth> out = new ArrayList<>();
        for (FeeDate fd : feedateRepository.findAllByAcademicYear_IdAndSchool_IdOrderByIdDesc(year.getId(), schoolId)) {
            if (fd.getMonthMaster() == null || fd.getFeeSubmissiondate() == null) continue;
            out.add(new DuesSchedule.DueMonth(fd.getMonthMaster().getId(), fd.getMonthMaster().getMonthName(), toLocalDate(fd.getFeeSubmissiondate())));
        }
        out.sort((a, b) -> a.dueDate().compareTo(b.dueDate()));
        return out;
    }

    /**
     * Runs the reminder for one school and day. PREVIEW computes everything and changes nothing.
     * {@code forcedMonthId} (SEND_NOW / PREVIEW only) reminds for that month even when today is not a reminder day.
     */
    public Map<String, Object> run(Long schoolId, LocalDate today, Mode mode, Long forcedMonthId) {
        Map<String, Object> result = new LinkedHashMap<>();
        List<String> problems = new ArrayList<>();
        result.put("problems", problems);
        DuesReminderSettings s = settingsService.load(schoolId);
        School school = schoolRepository.findById(schoolId).orElse(null);
        AcademicYear year = academicyearService.getCurrentAcademicYear(schoolId);
        if (school == null || year == null) {
            problems.add("No current session found for this school.");
            return result;
        }
        result.put("session", year.getSessionFormat());

        List<DuesSchedule.DueMonth> months = dueMonths(schoolId);
        Optional<DuesSchedule.Target> target;
        if (forcedMonthId != null && mode != Mode.SCHEDULED) {
            target = months.stream().filter(m -> forcedMonthId.equals(m.monthId())).findFirst()
                    .map(m -> new DuesSchedule.Target(m, DuesSchedule.Kind.MANUAL, 0));
            if (target.isEmpty()) problems.add("That month has no due date in Fee Date.");
        } else {
            target = DuesSchedule.targetFor(today, months, s);
        }
        if (months.isEmpty()) {
            problems.add("No due dates are set for this session (Admin > Fee Date), so no reminder can be scheduled.");
        }

        Map<String, String[]> texts = settingsService.texts(schoolId);
        Set<Long> remindedToday = new HashSet<>();
        int reminded = 0;
        int skipped = 0;
        BigDecimal totalDue = BigDecimal.ZERO;
        Map<String, int[]> perClassCount = new TreeMap<>();
        Map<String, BigDecimal> perClassAmount = new TreeMap<>();
        List<Map<String, Object>> rows = new ArrayList<>();
        Set<Long> withDevice = new HashSet<>();

        if (target.isPresent()) {
            DuesSchedule.Target t = target.get();
            result.put("month", t.month().monthName());
            result.put("monthId", t.month().monthId());
            result.put("dueDate", t.month().dueDate().toString());
            result.put("kind", t.kind().name());
            result.put("repeatNo", t.repeatNo());
            int cap = DuesSchedule.maxPerMonth(s);

            List<Owing> owing = owingForMonth(school, year, t.month().monthId(), s.getMinAmount(), problems);
            Map<Long, FeeDuesReminderLog> logs = new HashMap<>();
            if (!owing.isEmpty()) {
                List<Long> ids = owing.stream().map(Owing::academicStudentId).toList();
                for (FeeDuesReminderLog l : chunked(ids, c -> logRepository.findAllByMonthMasterIdAndAcademicStudentIdIn(t.month().monthId(), c))) {
                    logs.put(l.getAcademicStudentId(), l);
                }
                withDevice.addAll(chunked(ids, logRepository::findStudentsWithDevice));
            }
            for (Owing o : owing) {
                FeeDuesReminderLog l = logs.get(o.academicStudentId());
                boolean already = l != null && today.equals(l.getLastSentOn());
                boolean capped = l != null && t.kind() != DuesSchedule.Kind.MANUAL && l.getRemindersSent() >= cap;
                if (already || capped) {
                    skipped++;
                    continue;
                }
                totalDue = totalDue.add(o.amount());
                perClassCount.computeIfAbsent(o.className(), k -> new int[1])[0]++;
                perClassAmount.merge(o.className(), o.amount(), BigDecimal::add);
                if (rows.size() < PREVIEW_ROWS) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("student", o.name());
                    row.put("className", o.className());
                    row.put("amount", o.amount());
                    row.put("hasApp", withDevice.contains(o.academicStudentId()));
                    rows.add(row);
                }
                if (mode != Mode.PREVIEW) {
                    String lang = DuesTexts.languageFor(s.getLanguage(), o.mediumName());
                    String[] tb = texts.get(FeeDuesMessage.KIND_REMINDER + "|" + lang);
                    String title = DuesTexts.fill(tb[0], o.name(), o.amount(), t.month().monthName(), t.month().dueDate(), school.getSchoolName());
                    String body = DuesTexts.fill(tb[1], o.name(), o.amount(), t.month().monthName(), t.month().dueDate(), school.getSchoolName());
                    if (!send(o.academicStudentId(), title, body)) {
                        problems.add("Push failed for one student (see the server log).");
                        continue;
                    }
                    recordReminder(l, school.getId(), year.getId(), o, t.month(), today);
                }
                remindedToday.add(o.academicStudentId());
                reminded++;
            }
        }

        int thanked = (s.isThanksOn()) ? thanks(school, year, s, texts, today, remindedToday, mode, problems) : 0;

        result.put("reminded", reminded);
        result.put("withApp", (int) remindedToday.stream().filter(withDevice::contains).count());
        result.put("skippedAlreadyReminded", skipped);
        result.put("totalDue", totalDue);
        result.put("thanked", thanked);
        List<Map<String, Object>> classes = new ArrayList<>();
        perClassCount.forEach((cls, n) -> {
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("className", cls);
            c.put("students", n[0]);
            c.put("amount", perClassAmount.get(cls));
            classes.add(c);
        });
        result.put("classes", classes);
        result.put("rows", rows);

        if (mode != Mode.PREVIEW && (reminded > 0 || thanked > 0)) {
            automationSettings.markSent(DuesReminderSettingsService.JOB, schoolId);
            if (s.isSummaryOn() && !s.getSummaryRecipients().isEmpty()) {
                sendSummary(schoolId, school, result, s.getSummaryRecipients(), problems);
            }
        }
        if (target.isEmpty() && forcedMonthId == null) {
            result.put("message", "No reminder is scheduled for " + today + " with these settings.");
        }
        log.info("Fee dues {} school={} month={} reminded={} skipped={} thanked={} problems={}", mode, schoolId,
                result.get("month"), reminded, skipped, thanked, problems.size());
        return result;
    }

    // ── dues from the existing calculator ───────────────────────────────────────────────────────

    /** Every Active student of the school + session that owes at least {@code min} for fees up to this month. */
    List<Owing> owingForMonth(School school, AcademicYear year, Long monthId, BigDecimal min, List<String> problems) {
        List<Object[]> classes = logRepository.findActiveClasses(school.getId(), year.getId());
        List<Owing> out = new ArrayList<>();
        BigDecimal floor = min == null || min.signum() <= 0 ? new BigDecimal("0.01") : min;
        for (Object[] c : classes) {
            Long mediumId = (Long) c[0], gradeId = (Long) c[1], sectionId = (Long) c[2];
            if (mediumId == null || gradeId == null || sectionId == null) continue;
            try {
                List<Owing> one = readTx.execute(st -> owingInClass(school, year, mediumId, gradeId, sectionId, monthId, problems));
                if (one != null) {
                    for (Owing o : one) {
                        if (o.amount() != null && o.amount().compareTo(floor) >= 0) out.add(o);
                    }
                }
            } catch (Exception e) {
                log.warn("Fee dues: class medium={} grade={} section={} skipped: {}", mediumId, gradeId, sectionId, e.toString());
                addOnce(problems, "Some classes could not be calculated (see the server log).");
            }
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private List<Owing> owingInClass(School school, AcademicYear year, Long mediumId, Long gradeId, Long sectionId,
                                     Long monthId, List<String> problems) {
        Map<String, String> params = new HashMap<>();
        params.put("grade", String.valueOf(gradeId));
        params.put("section", String.valueOf(sectionId));
        params.put("medium", String.valueOf(mediumId));
        params.put("month", String.valueOf(monthId));
        params.put("checkBoxes", String.valueOf(monthId));
        Map<String, Object> res = feeSubmissionService.calculateFeeReminder(params, school, year);
        if (res == null) return List.of();
        Object err = res.get("error");
        if (err != null) addOnce(problems, "Fee Reminder calculator: " + err);
        Map<Long, Map<String, Object>> data = (Map<Long, Map<String, Object>>) res.get("finalData");
        if (data == null || data.isEmpty()) return List.of();
        List<AcademicStudent> students = academicStudentRepository
                .findAllBySchool_IdAndMedium_IdAndGrade_IdAndSection_IdAndAcademicYear_IdAndStatusIgnoreCase(
                        school.getId(), mediumId, gradeId, sectionId, year.getId(), "Active");
        List<Owing> out = new ArrayList<>();
        for (AcademicStudent a : students) {
            if (Boolean.TRUE.equals(a.getIsMigrated())) continue;
            Map<String, Object> d = data.get(a.getId());
            if (d == null) continue;
            BigDecimal amount = toMoney(d.get("amount"));
            String cls = (a.getGrade() == null ? "" : a.getGrade().getGradeName())
                    + (a.getSection() == null ? "" : "-" + a.getSection().getSectionName());
            out.add(new Owing(a.getId(), a.getStudent() == null ? "" : a.getStudent().getStudentName(), cls,
                    a.getMedium() == null ? null : a.getMedium().getMediumName(), amount));
        }
        return out;
    }

    // ── thank-you ───────────────────────────────────────────────────────────────────────────────

    private int thanks(School school, AcademicYear year, DuesReminderSettings s, Map<String, String[]> texts, LocalDate today,
                       Set<Long> remindedToday, Mode mode, List<String> problems) {
        List<FeeDuesReminderLog> open = logRepository.findOpenForThanks(school.getId(), year.getId(), today.minusDays(THANKS_LOOKBACK_DAYS));
        if (open.isEmpty()) return 0;
        // Per student: the latest reminded month decides ("all dues up to <that month> are paid").
        Map<Long, FeeDuesReminderLog> latest = new HashMap<>();
        Map<Long, List<FeeDuesReminderLog>> byStudent = new HashMap<>();
        for (FeeDuesReminderLog l : open) {
            if (remindedToday.contains(l.getAcademicStudentId())) continue;
            byStudent.computeIfAbsent(l.getAcademicStudentId(), k -> new ArrayList<>()).add(l);
            latest.merge(l.getAcademicStudentId(), l, (a, b) -> later(a, b));
        }
        Map<Long, String> monthNames = new HashMap<>();
        for (DuesSchedule.DueMonth m : dueMonths(school.getId())) monthNames.put(m.monthId(), m.monthName());

        int thanked = 0;
        Map<Long, List<Long>> studentsByMonth = latest.values().stream().collect(Collectors.groupingBy(
                FeeDuesReminderLog::getMonthMasterId, Collectors.mapping(FeeDuesReminderLog::getAcademicStudentId, Collectors.toList())));
        for (Map.Entry<Long, List<Long>> e : studentsByMonth.entrySet()) {
            Long monthId = e.getKey();
            Set<Long> wanted = new HashSet<>(e.getValue());
            List<Owing> stillOwing = owingForMonth(school, year, monthId, new BigDecimal("0.01"), problems);
            Set<Long> owingIds = stillOwing.stream().map(Owing::academicStudentId).collect(Collectors.toSet());
            Map<Long, String[]> nameAndMedium = namesOf(wanted);
            for (Long id : wanted) {
                if (owingIds.contains(id) || !nameAndMedium.containsKey(id)) continue;   // still owes, or no longer Active
                if (mode != Mode.PREVIEW) {
                    String[] nm = nameAndMedium.get(id);
                    String lang = DuesTexts.languageFor(s.getLanguage(), nm[1]);
                    String[] tb = texts.get(FeeDuesMessage.KIND_THANKS + "|" + lang);
                    String month = monthNames.getOrDefault(monthId, "");
                    LocalDate due = latest.get(id).getDueDate();
                    if (!send(id, DuesTexts.fill(tb[0], nm[0], BigDecimal.ZERO, month, due, school.getSchoolName()),
                            DuesTexts.fill(tb[1], nm[0], BigDecimal.ZERO, month, due, school.getSchoolName()))) {
                        continue;
                    }
                    List<FeeDuesReminderLog> mine = byStudent.get(id);
                    writeTx.executeWithoutResult(st -> {
                        for (FeeDuesReminderLog l : mine) {
                            l.setThankedOn(today);
                            logRepository.save(l);
                        }
                    });
                }
                thanked++;
            }
        }
        return thanked;
    }

    private Map<Long, String[]> namesOf(Collection<Long> academicStudentIds) {
        Map<Long, String[]> out = new HashMap<>();
        readTx.executeWithoutResult(st -> {
            for (AcademicStudent a : academicStudentRepository.findAllById(academicStudentIds)) {
                if (a.getStatus() == null || !"ACTIVE".equalsIgnoreCase(a.getStatus())) continue;
                out.put(a.getId(), new String[]{a.getStudent() == null ? "" : a.getStudent().getStudentName(),
                        a.getMedium() == null ? null : a.getMedium().getMediumName()});
            }
        });
        return out;
    }

    // ── sending and recording ───────────────────────────────────────────────────────────────────

    private boolean send(Long academicStudentId, String title, String body) {
        try {
            AcademicStudent ref = new AcademicStudent();
            ref.setId(academicStudentId);
            pushService.sendToStudents(List.of(ref), title, body, PushNotificationService.TYPE_FEE);
            return true;
        } catch (Exception e) {
            log.warn("Fee dues push failed for academicStudentId={}: {}", academicStudentId, e.toString());
            return false;
        }
    }

    private void recordReminder(FeeDuesReminderLog existing, Long schoolId, Long yearId, Owing o, DuesSchedule.DueMonth m, LocalDate today) {
        try {
            writeTx.executeWithoutResult(st -> {
                FeeDuesReminderLog l = existing;
                if (l == null) {
                    l = new FeeDuesReminderLog();
                    l.setSchoolId(schoolId);
                    l.setAcademicYearId(yearId);
                    l.setAcademicStudentId(o.academicStudentId());
                    l.setMonthMasterId(m.monthId());
                }
                l.setDueDate(m.dueDate());
                l.setRemindersSent(l.getRemindersSent() + 1);
                l.setLastSentOn(today);
                l.setLastAmount(o.amount());
                l.setThankedOn(null);
                logRepository.save(l);
            });
        } catch (Exception e) {
            log.warn("Fee dues log not written for academicStudentId={}: {}", o.academicStudentId(), e.toString());
        }
    }

    private void sendSummary(Long schoolId, School school, Map<String, Object> r, List<String> to, List<String> problems) {
        try {
            AutomationSettings account = automationSettings.load(schoolId);
            if (!account.isAccountReady()) {
                addOnce(problems, "Summary email not sent: the email account is not set up (App Config > Email Account).");
                return;
            }
            StringBuilder b = new StringBuilder();
            b.append("Fee dues reminder - ").append(school.getSchoolName()).append(", ").append(LocalDate.now()).append("\n\n");
            if (r.get("month") != null) {
                b.append("Reminded for fees up to ").append(r.get("month")).append(" (due ").append(r.get("dueDate")).append(")\n");
            }
            b.append("Students reminded: ").append(r.get("reminded")).append(" (").append(r.get("withApp")).append(" with the parent app)\n");
            b.append("Total dues of these students: Rs ").append(DuesTexts.indian((BigDecimal) r.get("totalDue"))).append("\n");
            b.append("Thank-you messages (dues cleared): ").append(r.get("thanked")).append("\n\n");
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> classes = (List<Map<String, Object>>) r.get("classes");
            if (classes != null && !classes.isEmpty()) {
                b.append("By class:\n");
                for (Map<String, Object> c : classes) {
                    b.append("  ").append(c.get("className")).append(": ").append(c.get("students")).append(" students, Rs ")
                            .append(DuesTexts.indian((BigDecimal) c.get("amount"))).append("\n");
                }
            }
            b.append("\nParents without the app did not receive the push. See Admin > Data Health for missing or unlinked mobile numbers.");
            mailService.send(account, to, "Fee dues reminder summary - " + school.getSchoolName(), b.toString(), false);
        } catch (Exception e) {
            log.warn("Fee dues summary email failed for school {}: {}", schoolId, e.toString());
            addOnce(problems, "Summary email could not be sent (see the server log).");
        }
    }

    // ── helpers ─────────────────────────────────────────────────────────────────────────────────

    private static FeeDuesReminderLog later(FeeDuesReminderLog a, FeeDuesReminderLog b) {
        if (a.getDueDate() == null) return b;
        if (b.getDueDate() == null) return a;
        return b.getDueDate().isAfter(a.getDueDate()) ? b : a;
    }

    private static <T> List<T> chunked(List<Long> ids, java.util.function.Function<List<Long>, List<T>> query) {
        List<T> out = new ArrayList<>();
        for (int i = 0; i < ids.size(); i += 1000) {
            out.addAll(query.apply(ids.subList(i, Math.min(ids.size(), i + 1000))));
        }
        return out;
    }

    private static void addOnce(List<String> problems, String p) {
        if (!problems.contains(p) && problems.size() < 10) problems.add(p);
    }

    static BigDecimal toMoney(Object v) {
        if (v == null) return BigDecimal.ZERO;
        if (v instanceof BigDecimal b) return b;
        try {
            return new BigDecimal(v.toString());
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }

    static LocalDate toLocalDate(Date d) {
        if (d instanceof java.sql.Date sd) return sd.toLocalDate();
        return d.toInstant().atZone(java.time.ZoneId.systemDefault()).toLocalDate();
    }
}
