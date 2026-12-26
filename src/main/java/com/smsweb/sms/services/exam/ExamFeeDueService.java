package com.smsweb.sms.services.exam;

import com.smsweb.sms.models.admin.AcademicYear;
import com.smsweb.sms.models.admin.School;
import com.smsweb.sms.models.student.AcademicStudent;
import com.smsweb.sms.repositories.exam.ExamStudentRepository;
import com.smsweb.sms.services.dues.DuesReminderService;
import com.smsweb.sms.services.dues.DuesSchedule;
import com.smsweb.sms.services.fees.FeeSubmissionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/** Each student's fee due, from the same calculator as the Fee Reminder screen. It only reads. */
@Service
public class ExamFeeDueService {
    private static final Logger log = LoggerFactory.getLogger(ExamFeeDueService.class);

    public record Month(Long id, String name) {
    }

    public record Dues(List<Month> months, Long monthId, Map<Long, BigDecimal> amounts, String problem) {
    }

    private final DuesReminderService reminders;
    private final FeeSubmissionService fees;
    private final ExamStudentRepository examStudents;
    private final TransactionTemplate readTx;

    public ExamFeeDueService(DuesReminderService reminders, FeeSubmissionService fees,
                             ExamStudentRepository examStudents, PlatformTransactionManager transactions) {
        this.reminders = reminders;
        this.fees = fees;
        this.examStudents = examStudents;
        this.readTx = new TransactionTemplate(transactions);
        this.readTx.setReadOnly(true);
    }

    /** Dues up to the chosen fee month, or else up to the latest month due by the end of this month. */
    public Dues dues(School school, AcademicYear year, Long gradeId, Long mediumId, Long monthId) {
        List<DuesSchedule.DueMonth> due = reminders.dueMonths(school.getId());
        List<Month> months = due.stream().map(m -> new Month(m.monthId(), m.monthName())).toList();
        if (due.isEmpty()) {
            return new Dues(months, null, Map.of(), "Fee dates are not set for this session, so dues are not shown.");
        }
        LocalDate endOfMonth = LocalDate.now().withDayOfMonth(1).plusMonths(1).minusDays(1);
        DuesSchedule.DueMonth chosen = due.stream().filter(m -> m.monthId().equals(monthId)).findFirst()
                .orElseGet(() -> due.stream().filter(m -> !m.dueDate().isAfter(endOfMonth))
                        .reduce((first, second) -> second).orElse(due.get(0)));
        Set<Long> sections = new LinkedHashSet<>();
        for (AcademicStudent a : examStudents.activeStudents(school.getId(), year.getId(), mediumId, gradeId)) {
            sections.add(a.getSection().getId());
        }
        Map<Long, BigDecimal> amounts = new HashMap<>();
        String problem = null;
        for (Long sectionId : sections) {
            Map<String, String> params = new HashMap<>();
            params.put("grade", String.valueOf(gradeId));
            params.put("section", String.valueOf(sectionId));
            params.put("medium", String.valueOf(mediumId));
            params.put("month", String.valueOf(chosen.monthId()));
            params.put("checkBoxes", String.valueOf(chosen.monthId()));
            try {
                Map<?, ?> result = readTx.execute(status -> fees.calculateFeeReminder(params, school, year));
                if (result == null || result.get("error") != null) {
                    problem = "Some fee dues could not be calculated. Check them on the Fee Reminder screen.";
                }
                if (result != null && result.get("finalData") instanceof Map<?, ?> data) {
                    data.forEach((id, value) -> {
                        if (id instanceof Long student && value instanceof Map<?, ?> d && d.get("amount") != null) {
                            amounts.put(student, new BigDecimal(String.valueOf(d.get("amount"))));
                        }
                    });
                }
            } catch (Exception e) {
                log.warn("Exam fee dues: grade={} medium={} section={} skipped: {}", gradeId, mediumId, sectionId, e.toString());
                problem = "Some fee dues could not be calculated. Check them on the Fee Reminder screen.";
            }
        }
        return new Dues(months, chosen.monthId(), amounts, problem);
    }
}
