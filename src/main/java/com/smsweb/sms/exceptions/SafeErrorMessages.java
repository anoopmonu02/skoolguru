package com.smsweb.sms.exceptions;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.security.SecureRandom;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Keeps technical error text (SQL, table/column names, exception and class names, stack details)
 * away from users (Dec 2026). A technical message is replaced by a plain one with a short
 * reference, and the original is written to the log under that reference ("SAFE-ERROR ref=...")
 * so support can still find it. Normal user messages ("Fee for April has already been
 * submitted...", "Receipt not found.") are left exactly as they are.
 *
 * Used centrally by SafeErrorResponseAdvice (JSON / text responses), SafeErrorInterceptor
 * (page messages and flash messages) and GlobalExceptionHandler, so the ~160 places that pass
 * e.getMessage() to the screen did not need to change.
 */
public final class SafeErrorMessages {

    private static final Logger log = LoggerFactory.getLogger(SafeErrorMessages.class);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final char[] REF_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();

    private static final List<Pattern> TECHNICAL = List.of(
            Pattern.compile("\\b(java|javax|jakarta|tools\\.jackson|org\\.(hibernate|springframework|apache|flywaydb|thymeleaf|mariadb)|com\\.(smsweb|mysql|zaxxer|fasterxml))\\.[\\w.$]+"),
            Pattern.compile("[A-Za-z]*Exception\\b"),
            Pattern.compile("\\b(SQL|JDBC|Hibernate|HHH\\d+|JPA|JPQL|SQLState)\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("constraint|foreign key|primary key|duplicate entry '[^']*' for key|data truncat", Pattern.CASE_INSENSITIVE),
            Pattern.compile("could not (execute|extract|prepare|initialize|commit|open|serialize|deserialize|convert|read|write|resolve)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("nested exception|stack ?trace|\\.java:\\d+", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(unknown|ambiguous) column|\\b(table|column|field) '[^']*'", Pattern.CASE_INSENSITIVE),
            Pattern.compile("for input string|no value present|cannot invoke|because \"?[\\w.()\"]+\"? is null", Pattern.CASE_INSENSITIVE),
            Pattern.compile("index -?\\d+ out of bounds|query did not return a unique|lazily initialize|detached entity|no enum constant", Pattern.CASE_INSENSITIVE),
            Pattern.compile("deadlock|lock wait timeout|communications link failure|access denied for user|too many connections", Pattern.CASE_INSENSITIVE),
            Pattern.compile("failed to convert|required request (body|parameter)|content type '|cannot deserialize|unrecognized field", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^\\s*(error\\s*:?\\s*)?null\\s*$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\bselect\\b[^.]*\\bfrom\\s+`?\\w+`?[^.]*\\bwhere\\s+[\\w.`]+\\s*(=|<|>|like\\b|in\\b|is\\b)|\\binsert into\\s+\\w+|\\bupdate\\s+`?\\w+`?\\s+set\\b", Pattern.CASE_INSENSITIVE));

    private SafeErrorMessages() {}

    /** True when the text looks like a technical error rather than a message written for users. */
    public static boolean isTechnical(String text) {
        if (text == null) return false;
        for (Pattern p : TECHNICAL) {
            if (p.matcher(text).find()) return true;
        }
        return false;
    }

    /** Returns the text unchanged when it is a normal message, otherwise a plain message with a reference. */
    public static String clean(String text, String where) {
        if (!isTechnical(text)) return text;
        String prefix = "";
        String body = text;
        if (text.startsWith("error#####")) { // existing "error#####message" convention of some upload screens
            prefix = "error#####";
            body = text.substring(prefix.length());
        }
        String ref = newRef();
        log.warn("SAFE-ERROR ref={} at={} original={}", ref, where, body.replaceAll("[\\r\\n]+", " "));
        // "Duplicate entry for: Hindi. <raw database text>" -> keep the readable first sentence.
        int dot = body.indexOf(". ");
        if (dot > 0 && !isTechnical(body.substring(0, dot))) {
            return prefix + body.substring(0, dot) + ". (Reference: " + ref + ")";
        }
        return prefix + userMessage(ref);
    }

    /** The message users see for an unexpected problem. */
    public static String userMessage(String ref) {
        return "Something went wrong and the action could not be completed. Please try again. "
                + "If it keeps happening, tell the administrator this reference: " + ref + ".";
    }

    public static String newRef() {
        char[] c = new char[6];
        for (int i = 0; i < c.length; i++) c[i] = REF_CHARS[RANDOM.nextInt(REF_CHARS.length)];
        return "ERR-" + new String(c);
    }
}
