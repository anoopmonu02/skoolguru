package com.smsweb.sms.services.fees;

import com.smsweb.sms.models.admin.AcademicYear;
import com.smsweb.sms.models.admin.Fine;
import com.smsweb.sms.models.admin.School;
import com.smsweb.sms.models.student.AcademicStudent;
import com.smsweb.sms.models.universal.Grade;
import com.smsweb.sms.repositories.admin.FineRepository;
import com.smsweb.sms.repositories.student.AcademicStudentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Example used throughout: 2 months x Tuition ₹1,000 (head 7) + Exam ₹250 (head 9),
 * opening balance ₹100.50 (screen drops the 50 paise), discount ₹300, fine ₹50.
 * Expected total = trunc(100.50) + 2,250 - 0 - 300 = 2,050 -> + 50 = 2,100.
 */
class FeeAmountVerifierTest {

    private FeeSubmissionService fees;
    private AcademicStudentRepository students;
    private FineRepository fineRepo;
    private School school;
    private AcademicYear year;

    @BeforeEach
    void setUp() {
        fees = mock(FeeSubmissionService.class);
        students = mock(AcademicStudentRepository.class);
        fineRepo = mock(FineRepository.class);
        school = new School();
        school.setId(1L);
        year = new AcademicYear();
        year.setId(2L);

        Grade grade = new Grade();
        grade.setId(3L);
        AcademicStudent st = new AcademicStudent();
        st.setId(10L);
        st.setSchool(school);
        st.setAcademicYear(year);
        st.setGrade(grade);
        st.setOpeningBalance(new BigDecimal("100.50"));
        when(students.findById(10L)).thenReturn(Optional.of(st));

        when(fees.sortMonthsByPriority(anyLong(), anyLong(), anyList())).thenAnswer(i -> i.getArgument(2));
        when(fees.getLastFeeSubmissionOfStudentForBalance(1L, 2L, 10L)).thenReturn(null);

        Map<String, Object> feeDetails = new HashMap<>();
        feeDetails.put("feelist", List.of(head(7L, "2000"), head(9L, "250")));
        feeDetails.put("paymentlist", Map.of("amount", 0.0));
        when(fees.getFeeDetailsBasedOnMonth(eq(1L), eq(2L), eq(10L), anyString(), eq(3L))).thenReturn(feeDetails);

        Map<String, Object> disc = new HashMap<>();
        disc.put("discountdata", List.of(Map.of("amount", new BigDecimal("300"))));
        when(fees.getDiscountDetailsBasedOnMonth(eq(1L), eq(2L), eq(10L), anyString(), eq(3L))).thenReturn(disc);

        Fine fine = new Fine();
        fine.setFineAmount(50);
        fine.setMaxCalculated(3);
        when(fineRepo.findAllByAcademicYear_IdAndSchool_Id(2L, 1L)).thenReturn(List.of(fine));
        when(fees.calculateFine(anyList(), any(), any(), anyInt(), any())).thenReturn(50);
    }

    private static Map<String, Object> head(Long id, String amount) {
        Map<String, Object> m = new HashMap<>();
        m.put("feeid", id);
        m.put("amount", new BigDecimal(amount));
        return m;
    }

    private FeeAmountVerifier verifier(String mode) {
        return new FeeAmountVerifier(fees, students, fineRepo, mode);
    }

    /** What an honest fee screen posts for the example. */
    private Map<String, String[]> honest() {
        Map<String, String[]> p = new HashMap<>();
        p.put("academicStudent.id", new String[]{"10"});
        p.put("months", new String[]{"April", "May"});
        p.put("headName", new String[]{"Tuition###2000###7", "Exam###250###9"});
        p.put("totalAmount", new String[]{"2100"});
        p.put("fineAmount", new String[]{"50"});
        p.put("discountAmount", new String[]{"300"});
        p.put("fullPaymentAmount", new String[]{"0.0"});
        p.put("paidAmount", new String[]{"2000"});
        p.put("balanceAmount", new String[]{"100"});
        return p;
    }

    @Test
    void honestSubmissionMatchesInEveryMode() {
        assertFalse(verifier("enforce").check(honest(), school, year, "clerk").reject());
        assertFalse(verifier("log").check(honest(), school, year, "clerk").reject());
    }

    @Test
    void lowerTotalIsRejectedInEnforceWithTheFiguresInTheMessage() {
        Map<String, String[]> p = honest();
        p.put("totalAmount", new String[]{"1800"});
        p.put("balanceAmount", new String[]{"-200"});
        FeeAmountVerifier.Outcome o = verifier("enforce").check(p, school, year, "clerk");
        assertTrue(o.reject());
        assertTrue(o.message().contains("Total: screen ₹1800.00, system ₹2100.00"), o.message());
        assertTrue(o.message().contains("Nothing was saved"));
    }

    @Test
    void logModeNeverBlocksEvenWhenAmountsDiffer() {
        Map<String, String[]> p = honest();
        p.put("fineAmount", new String[]{"0"});
        p.put("totalAmount", new String[]{"2050"});
        assertFalse(verifier("log").check(p, school, year, "clerk").reject());
    }

    @Test
    void waivedFineFakeDiscountAndInconsistentBalanceAreCaught() {
        Map<String, String[]> p = honest();
        p.put("fineAmount", new String[]{"0"});
        p.put("discountAmount", new String[]{"900"});
        p.put("balanceAmount", new String[]{"0"});
        String msg = verifier("enforce").check(p, school, year, "clerk").message();
        assertTrue(msg.contains("Fine: screen ₹0.00, system ₹50.00"), msg);
        assertTrue(msg.contains("Discount: screen ₹900.00, system ₹300.00"), msg);
        assertTrue(msg.contains("Balance: screen ₹0.00, system ₹100.00"), msg);
    }

    @Test
    void migrationDiscountOnlyForPermittedUsers() {
        Map<String, String[]> p = honest();
        p.put("migrationDiscountAmount", new String[]{"100"});
        p.put("totalAmount", new String[]{"2000"});
        p.put("paidAmount", new String[]{"2000"});
        p.put("balanceAmount", new String[]{"0"});
        when(fees.isMigrationDiscountFieldEnabledForCurrentUser()).thenReturn(false);
        assertTrue(verifier("enforce").check(p, school, year, "clerk").message().contains("not allowed"));
        when(fees.isMigrationDiscountFieldEnabledForCurrentUser()).thenReturn(true);
        assertFalse(verifier("enforce").check(p, school, year, "admin").reject());
    }

    @Test
    void editedFeeHeadAndPaidAboveTotalAreCaught() {
        Map<String, String[]> p = honest();
        p.put("headName", new String[]{"Tuition###1500###7", "Exam###250###9"});
        p.put("paidAmount", new String[]{"2500"});
        p.put("balanceAmount", new String[]{"-400"});
        String msg = verifier("enforce").check(p, school, year, "clerk").message();
        assertTrue(msg.contains("Fee head 7: screen ₹1500.00, system ₹2000.00"), msg);
        assertTrue(msg.contains("more than the total"), msg);
    }

    @Test
    void studentOfAnotherBranchIsRejected() {
        School other = new School();
        other.setId(99L);
        students.findById(10L).get().setSchool(other);
        assertTrue(verifier("enforce").check(honest(), school, year, "clerk").message().contains("does not belong"));
    }

    @Test
    void anErrorInsideTheCheckOnlyBlocksInEnforce() {
        when(fees.getFeeDetailsBasedOnMonth(anyLong(), anyLong(), anyLong(), anyString(), anyLong()))
                .thenThrow(new RuntimeException("db down"));
        assertFalse(verifier("log").check(honest(), school, year, "clerk").reject());
        FeeAmountVerifier.Outcome o = verifier("enforce").check(honest(), school, year, "clerk");
        assertTrue(o.reject());
        assertTrue(o.message().contains("could not be verified"));
    }

    @Test
    void offModeDoesNothing() {
        Map<String, String[]> p = honest();
        p.put("totalAmount", new String[]{"1"});
        assertFalse(verifier("off").check(p, school, year, "clerk").reject());
        verifyNoInteractions(students);
    }
}
