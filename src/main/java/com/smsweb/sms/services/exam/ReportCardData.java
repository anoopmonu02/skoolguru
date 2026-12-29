package com.smsweb.sms.services.exam;

import java.math.BigDecimal;
import java.util.List;

/** What the printed report cards of one grade need. */
public final class ReportCardData {
    private ReportCardData() {
    }

    public record Month(String name, int present, int working) {
    }

    /** months is empty unless the branch prints attendance month by month. */
    public record Attendance(List<Month> months, int present, int working, String percent) {
    }

    /** papers has one entry per paper column of the grade; empty text where the subject has no such paper. */
    public record Line(String subject, boolean counted, List<String> papers, String max, String obtained,
                       boolean failed) {
    }

    public record GradeLine(String subject, String grade) {
    }

    public record Card(Integer rollNo, String srNo, String name, String fatherName, String section,
                       List<Line> lines, List<GradeLine> grades, String total, String maxTotal, String percent,
                       String result, String division, Integer rank, Attendance attendance) {
    }

    /** papers is empty when every subject of the grade has a single paper. */
    public record Cards(List<Card> cards, List<String> papers, boolean someNotCounted, String attendanceMode,
                        List<String> warnings) {
    }

    static String number(BigDecimal value) {
        return value == null ? "" : value.stripTrailingZeros().toPlainString();
    }
}
