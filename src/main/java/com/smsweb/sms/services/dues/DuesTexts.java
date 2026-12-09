package com.smsweb.sms.services.dues;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;

/**
 * NEW (fee dues reminder). Default texts and placeholder filling. Placeholders: {student}, {amount}, {month},
 * {duedate}, {school}. Texts are plain (never HTML); push notifications show them as they are.
 */
public final class DuesTexts {

    public static final String LANG_EN = "EN";
    public static final String LANG_HI = "HI";
    /** Setting value: choose per student by medium (Hindi medium = Hindi, every other medium = English). */
    public static final String LANG_BY_MEDIUM = "MEDIUM";

    public static final String[] PLACEHOLDERS = {"{student}", "{amount}", "{month}", "{duedate}", "{school}"};

    /** kind|lang to {title, body}. */
    private static final Map<String, String[]> DEFAULTS = Map.of(
            "REMINDER|EN", new String[]{"Fee reminder",
                    "Fee of Rs {amount} is due for {student} (fees up to {month}). Last date: {duedate}. Please ignore if already paid. - {school}"},
            "REMINDER|HI", new String[]{"शुल्क अनुस्मारक",
                    "{student} का {month} तक का शुल्क ₹{amount} बकाया है। अंतिम तिथि: {duedate}। यदि जमा कर दिया है तो कृपया ध्यान न दें। - {school}"},
            "THANKS|EN", new String[]{"Fees received",
                    "Thank you! All fees of {student} up to {month} are paid. - {school}"},
            "THANKS|HI", new String[]{"शुल्क प्राप्त",
                    "धन्यवाद! {student} का {month} तक का पूरा शुल्क जमा हो गया है। - {school}"});

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    private DuesTexts() {
    }

    public static String[] defaults(String kind, String lang) {
        String[] d = DEFAULTS.get(kind + "|" + (LANG_HI.equals(lang) ? LANG_HI : LANG_EN));
        return new String[]{d[0], d[1]};
    }

    /** The language one student gets: the fixed setting, or by the student's medium name. */
    public static String languageFor(String setting, String mediumName) {
        if (LANG_HI.equals(setting)) return LANG_HI;
        if (LANG_BY_MEDIUM.equals(setting)) {
            return mediumName != null && mediumName.toLowerCase(Locale.ROOT).contains("hindi") ? LANG_HI : LANG_EN;
        }
        return LANG_EN;
    }

    public static String fill(String template, String student, BigDecimal amount, String month, LocalDate dueDate, String school) {
        String t = template == null ? "" : template;
        return t.replace("{student}", safe(student))
                .replace("{amount}", amount == null ? "0" : indian(amount))
                .replace("{month}", safe(month))
                .replace("{duedate}", dueDate == null ? "" : DATE.format(dueDate))
                .replace("{school}", safe(school))
                .trim();
    }

    /** 125000 -> 1,25,000 (Indian grouping), no decimals when the amount is whole. */
    static String indian(BigDecimal amount) {
        BigDecimal a = amount.setScale(2, RoundingMode.HALF_UP);
        boolean whole = a.stripTrailingZeros().scale() <= 0;
        long rupees = a.abs().longValue();
        String digits = Long.toString(rupees);
        StringBuilder out = new StringBuilder();
        int len = digits.length();
        if (len <= 3) {
            out.append(digits);
        } else {
            String head = digits.substring(0, len - 3);
            String tail = digits.substring(len - 3);
            StringBuilder h = new StringBuilder();
            for (int i = head.length(); i > 0; i -= 2) {
                h.insert(0, head.substring(Math.max(0, i - 2), i));
                if (i - 2 > 0) h.insert(0, ',');
            }
            out.append(h).append(',').append(tail);
        }
        if (!whole) {
            String paise = new DecimalFormat("00", DecimalFormatSymbols.getInstance(Locale.ROOT))
                    .format(a.abs().remainder(BigDecimal.ONE).movePointRight(2).intValue());
            out.append('.').append(paise);
        }
        return (a.signum() < 0 ? "-" : "") + out;
    }

    private static String safe(String s) {
        return s == null ? "" : s.trim();
    }
}
