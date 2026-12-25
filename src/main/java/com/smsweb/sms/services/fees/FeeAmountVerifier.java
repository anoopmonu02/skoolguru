package com.smsweb.sms.services.fees;

import com.smsweb.sms.models.admin.AcademicYear;
import com.smsweb.sms.models.admin.Fine;
import com.smsweb.sms.models.admin.School;
import com.smsweb.sms.models.fees.FeeSubmission;
import com.smsweb.sms.models.student.AcademicStudent;
import com.smsweb.sms.repositories.admin.FineRepository;
import com.smsweb.sms.repositories.student.AcademicStudentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/**
 * Phase A of "fee amounts trusted from the browser" (Dec 2026): a SEPARATE, read-only check that
 * recalculates a fee submission on the server and compares it with what the fee screen posted.
 * It does not touch FeeSubmissionService.save() and never changes what is saved.
 *
 * Mode (app.fees.verify.mode / FEE_VERIFY_MODE):
 *   off     - not run.
 *   log     - DEFAULT. Differences are written to the log as "FEE-VERIFY MISMATCH ..."; the save
 *             continues exactly as before. If the check itself fails it logs and lets the save go.
 *   enforce - a difference rejects the submission before anything is saved (no receipt number
 *             is used) and the fee screen shows which amounts differ.
 *
 * The calculation re-uses the very server methods the fee screen calls when months are ticked
 * (getFeeDetailsBasedOnMonth, getDiscountDetailsBasedOnMonth, calculateFine, previous balance)
 * and copies the screen's arithmetic, including its parseInt() rounding of the previous balance
 * and of the running total before the fine, so an honest submission matches to the paisa.
 *
 * See the analysis note "skoolguru-fee-amount-verification-analysis-2026-12-10".
 */
@Service
public class FeeAmountVerifier {

    private static final Logger log = LoggerFactory.getLogger(FeeAmountVerifier.class);
    private static final BigDecimal TOLERANCE = new BigDecimal("0.01");

    public enum Mode { OFF, LOG, ENFORCE }

    /** What the controller should do. */
    public record Outcome(boolean reject, String message) {
        static final Outcome PROCEED = new Outcome(false, null);
    }

    private final FeeSubmissionService feeSubmissionService;
    private final AcademicStudentRepository academicStudentRepository;
    private final FineRepository fineRepository;
    private final Mode mode;

    public FeeAmountVerifier(FeeSubmissionService feeSubmissionService,
                             AcademicStudentRepository academicStudentRepository,
                             FineRepository fineRepository,
                             @Value("${app.fees.verify.mode:log}") String mode) {
        this.feeSubmissionService = feeSubmissionService;
        this.academicStudentRepository = academicStudentRepository;
        this.fineRepository = fineRepository;
        this.mode = parseMode(mode);
        log.info("Fee amount verification mode: {}", this.mode);
    }

    public Mode getMode() {
        return mode;
    }

    /**
     * Never throws. In LOG mode always returns PROCEED. In ENFORCE mode returns a rejection with
     * a message for the fee screen when the amounts differ or cannot be checked.
     */
    @Transactional(readOnly = true)
    public Outcome check(Map<String, String[]> params, School school, AcademicYear academicYear, String username) {
        if (mode == Mode.OFF) return Outcome.PROCEED;
        try {
            List<String> differences = new ArrayList<>();
            Expected expected = calculate(params, school, academicYear, differences);
            if (expected != null) compare(expected, params, differences);
            if (differences.isEmpty()) {
                log.debug("FEE-VERIFY OK academicStudentId={}", first(params, "academicStudent.id"));
                return Outcome.PROCEED;
            }
            log.warn("FEE-VERIFY MISMATCH mode={} user={} schoolId={} academicStudentId={} months={} :: {}",
                    mode, username, school != null ? school.getId() : null, first(params, "academicStudent.id"),
                    Arrays.toString(params.getOrDefault("months", new String[0])), String.join(" | ", differences));
            if (mode == Mode.ENFORCE) {
                return new Outcome(true, "Fee not saved: the amounts on the screen do not match the school's fee "
                        + "settings (" + String.join("; ", differences) + "). Nothing was saved and no receipt number "
                        + "was used. Please select the student and months again and re-check the amounts. "
                        + "If it happens again, contact the administrator.");
            }
            return Outcome.PROCEED;
        } catch (RuntimeException e) {
            log.error("FEE-VERIFY ERROR mode={} user={} academicStudentId={} - the check could not run",
                    mode, username, first(params, "academicStudent.id"), e);
            if (mode == Mode.ENFORCE) {
                return new Outcome(true, "Fee not saved: the amounts could not be verified right now. Nothing was "
                        + "saved and no receipt number was used. Please try again; if it keeps happening, "
                        + "contact the administrator.");
            }
            return Outcome.PROCEED; // LOG mode: a problem in the check must never block a fee
        }
    }

    // ── Server-side calculation (mirrors feesubmitform*.html) ────────────────

    static final class Expected {
        BigDecimal previousBalance = BigDecimal.ZERO;
        BigDecimal heads = BigDecimal.ZERO;
        Map<Long, BigDecimal> headAmounts = new LinkedHashMap<>();
        BigDecimal fullPayment = BigDecimal.ZERO;
        BigDecimal discount = BigDecimal.ZERO;
        BigDecimal fine = BigDecimal.ZERO;
        BigDecimal migrationDiscount = BigDecimal.ZERO;
        BigDecimal total = BigDecimal.ZERO;
    }

    /** Returns null (with a difference recorded) when the inputs themselves are not acceptable. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    Expected calculate(Map<String, String[]> params, School school, AcademicYear year, List<String> differences) {
        Long studentId = parseLong(first(params, "academicStudent.id"));
        AcademicStudent st = studentId != null ? academicStudentRepository.findById(studentId).orElse(null) : null;
        if (st == null) {
            differences.add("student not found");
            return null;
        }
        if (st.getSchool() == null || !st.getSchool().getId().equals(school.getId())
                || st.getAcademicYear() == null || !st.getAcademicYear().getId().equals(year.getId())) {
            differences.add("student does not belong to this branch and session");
            return null;
        }
        List<String> months = new ArrayList<>(Arrays.asList(params.getOrDefault("months", new String[0])));
        months.removeIf(m -> m == null || m.isBlank());
        if (months.isEmpty()) {
            differences.add("no month selected");
            return null;
        }
        months = feeSubmissionService.sortMonthsByPriority(school.getId(), year.getId(), months);
        String monthKey = String.join("-", months);
        Long gradeId = st.getGrade() != null ? st.getGrade().getId() : null;

        Expected e = new Expected();

        // 1. Previous balance - same rule as FeeSubmissionRestController.getStudentDetailForFee
        FeeSubmission last = feeSubmissionService.getLastFeeSubmissionOfStudentForBalance(school.getId(), year.getId(), st.getId());
        if (last != null) {
            e.previousBalance = last.getFeeSubmissionBalance() != null ? nz(last.getFeeSubmissionBalance().getBalanceAmount()) : BigDecimal.ZERO;
        } else {
            e.previousBalance = nz(st.getOpeningBalance());
        }

        // 2. Fee heads + full-payment discount
        Map feeDetails = feeSubmissionService.getFeeDetailsBasedOnMonth(school.getId(), year.getId(), st.getId(), monthKey, gradeId);
        if (feeDetails.containsKey("MonthError")) {
            throw new IllegalStateException("fee details: " + feeDetails.get("MonthError"));
        }
        List<Map<String, Object>> feeList = (List<Map<String, Object>>) feeDetails.get("feelist");
        if (feeList != null) {
            for (Map<String, Object> h : feeList) {
                BigDecimal amt = toBd(h.get("amount"));
                e.heads = e.heads.add(amt);
                e.headAmounts.merge(((Number) h.get("feeid")).longValue(), amt, BigDecimal::add);
            }
        }
        Map payment = (Map) feeDetails.get("paymentlist");
        BigDecimal fp = payment != null ? toBd(payment.get("amount")) : BigDecimal.ZERO;
        e.fullPayment = fp.compareTo(BigDecimal.ZERO) > 0 ? fp : BigDecimal.ZERO;

        // 3. Student discount (a student without one gets an error map there = no discount, as on screen)
        Map disc = feeSubmissionService.getDiscountDetailsBasedOnMonth(school.getId(), year.getId(), st.getId(), monthKey, gradeId);
        List<Map<String, Object>> discList = (List<Map<String, Object>>) disc.get("discountdata");
        if (discList != null) {
            for (Map<String, Object> d : discList) e.discount = e.discount.add(toBd(d.get("amount")));
        }

        // 4. Fine - same as FeeSubmissionRestController.getFineDetailsBasedOnMonth
        List<Fine> fines = fineRepository.findAllByAcademicYear_IdAndSchool_Id(year.getId(), school.getId());
        if (fines != null && !fines.isEmpty()) {
            Fine fine = fines.get(0);
            int max = fine.getFineAmount() * fine.getMaxCalculated();
            e.fine = BigDecimal.valueOf(feeSubmissionService.calculateFine(months, school, year, max, fine));
        }

        // 5. Screen arithmetic, including parseInt() truncation
        BigDecimal running = trunc(e.previousBalance).add(e.heads).subtract(e.fullPayment).subtract(e.discount);
        BigDecimal base = trunc(running).add(e.fine);

        // 6. Migration discount: admin-only and config-gated
        BigDecimal mig = parseBd(first(params, "migrationDiscountAmount"));
        if (mig == null) mig = BigDecimal.ZERO;
        if (mig.signum() < 0) {
            differences.add("migration discount cannot be negative");
        } else if (mig.signum() > 0 && !feeSubmissionService.isMigrationDiscountFieldEnabledForCurrentUser()) {
            differences.add("migration discount ₹" + money(mig) + " is not allowed for this user");
        }
        e.migrationDiscount = mig.max(BigDecimal.ZERO);
        e.total = base.subtract(e.migrationDiscount).max(BigDecimal.ZERO);
        return e;
    }

    void compare(Expected e, Map<String, String[]> params, List<String> differences) {
        diff(differences, "Total", parseBd(first(params, "totalAmount")), e.total);
        diff(differences, "Fine", orZero(parseBd(first(params, "fineAmount"))), e.fine);
        diff(differences, "Discount", orZero(parseBd(first(params, "discountAmount"))), e.discount);
        diff(differences, "Full payment discount", orZero(parseBd(first(params, "fullPaymentAmount"))), e.fullPayment);

        // Fee heads: "name###amount###feeheadId"
        Map<Long, BigDecimal> posted = new LinkedHashMap<>();
        for (String h : params.getOrDefault("headName", new String[0])) {
            String[] p = h != null ? h.split("###") : new String[0];
            Long id = p.length == 3 ? parseLong(p[2]) : null;
            BigDecimal amt = p.length == 3 ? parseBd(p[1]) : null;
            if (id == null || amt == null) {
                differences.add("unreadable fee head '" + h + "'");
                continue;
            }
            posted.merge(id, amt, BigDecimal::add);
        }
        if (!posted.keySet().equals(e.headAmounts.keySet())) {
            differences.add("fee heads differ (screen " + posted.keySet() + ", system " + e.headAmounts.keySet() + ")");
        } else {
            for (Map.Entry<Long, BigDecimal> en : e.headAmounts.entrySet()) {
                diff(differences, "Fee head " + en.getKey(), posted.get(en.getKey()), en.getValue());
            }
        }

        BigDecimal paid = parseBd(first(params, "paidAmount"));
        BigDecimal balance = parseBd(first(params, "balanceAmount"));
        if (paid == null) {
            differences.add("paid amount missing or not a number");
            return;
        }
        if (paid.signum() < 0) differences.add("paid amount ₹" + money(paid) + " is negative");
        if (paid.compareTo(e.total) > 0) differences.add("paid ₹" + money(paid) + " is more than the total ₹" + money(e.total));
        diff(differences, "Balance", balance, e.total.subtract(paid));
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private static void diff(List<String> out, String label, BigDecimal screen, BigDecimal system) {
        if (screen == null) {
            out.add(label + ": missing or not a number on screen, system ₹" + money(system));
        } else if (screen.subtract(system).abs().compareTo(TOLERANCE) > 0) {
            out.add(label + ": screen ₹" + money(screen) + ", system ₹" + money(system));
        }
    }

    private static Mode parseMode(String v) {
        try {
            return Mode.valueOf(v == null ? "LOG" : v.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            log.warn("Unknown app.fees.verify.mode '{}' - using LOG", v);
            return Mode.LOG;
        }
    }

    /** JavaScript parseInt() on a number: drops the fraction (toward zero). */
    static BigDecimal trunc(BigDecimal v) {
        return v.setScale(0, RoundingMode.DOWN);
    }

    private static String first(Map<String, String[]> params, String key) {
        String[] v = params.get(key);
        return v != null && v.length > 0 ? v[0] : null;
    }

    private static BigDecimal parseBd(String v) {
        if (v == null || v.isBlank()) return null;
        try {
            return new BigDecimal(v.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Long parseLong(String v) {
        try {
            return v == null || v.isBlank() ? null : Long.parseLong(v.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static BigDecimal toBd(Object o) {
        if (o == null) return BigDecimal.ZERO;
        if (o instanceof BigDecimal b) return b;
        return new BigDecimal(String.valueOf(o));
    }

    private static BigDecimal nz(BigDecimal v) { return v == null ? BigDecimal.ZERO : v; }
    private static BigDecimal orZero(BigDecimal v) { return v == null ? BigDecimal.ZERO : v; }
    private static String money(BigDecimal v) { return v == null ? "-" : v.setScale(2, RoundingMode.HALF_UP).toPlainString(); }
}
