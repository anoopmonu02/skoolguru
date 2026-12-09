package com.smsweb.sms.services.admin;

import com.smsweb.sms.models.admin.SystemConfig;
import com.smsweb.sms.models.fees.ReceiptSequence;
import com.smsweb.sms.repositories.admin.SystemConfigRepository;
import com.smsweb.sms.repositories.fees.ReceiptSequenceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Year;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Per-branch (per-school) receipt number prefix, stored in system_config:
 *
 *   config_name  = RECEIPT_PREFIX_{schoolId}   (e.g. RECEIPT_PREFIX_2)
 *   config_value = "DM"                         (A-Z / 0-9 only, 1..10 chars)
 *
 * Receipt numbers are built as {prefix}/{year}/{sequence}; the sequence is kept per
 * prefix + year in receipt_sequence (unchanged). Edited from App Config > General.
 *
 * Before this setting existed the prefix was guessed from the school NAME ("college" -> UC,
 * "school" -> US, "sansthan" -> DM). That guess is now only offered as a suggestion in the
 * UI (legacyPrefixFor) so a branch can keep its existing number series; fee submission is
 * refused until the prefix is set explicitly.
 *
 * Only letters and digits are allowed: "/" is the receipt separator, and receipt search
 * (FeeSubmissionService.getFeeDetailsForReceipt) turns "-" into "/".
 */
@Service
public class ReceiptPrefixConfigService {

    private static final Logger log = LoggerFactory.getLogger(ReceiptPrefixConfigService.class);

    public static final String CONFIG_KEY_PREFIX = "RECEIPT_PREFIX_";
    public static final int MAX_LENGTH = 10;
    private static final Pattern VALID = Pattern.compile("^[A-Z0-9]{1," + MAX_LENGTH + "}$");

    /** Message shown wherever a fee can't be saved because the prefix is missing. */
    public static final String NOT_CONFIGURED_MESSAGE =
            "Receipt numbering is not set up for this branch. Ask an administrator to set the receipt prefix in App Config > General.";

    private final SystemConfigRepository systemConfigRepository;
    private final ReceiptSequenceRepository receiptSequenceRepository;

    public ReceiptPrefixConfigService(SystemConfigRepository systemConfigRepository,
                                      ReceiptSequenceRepository receiptSequenceRepository) {
        this.systemConfigRepository = systemConfigRepository;
        this.receiptSequenceRepository = receiptSequenceRepository;
    }

    public static String configKey(Long schoolId) {
        return CONFIG_KEY_PREFIX + schoolId;
    }

    /** The configured prefix for this school, if any (blank/invalid stored values count as not configured). */
    public Optional<String> getPrefix(Long schoolId) {
        if (schoolId == null) return Optional.empty();
        return systemConfigRepository.findByConfigName(configKey(schoolId))
                .map(SystemConfig::getConfigValue)
                .map(v -> v == null ? "" : v.trim().toUpperCase())
                .filter(v -> VALID.matcher(v).matches());
    }

    public boolean isConfigured(Long schoolId) {
        return getPrefix(schoolId).isPresent();
    }

    /** Normalises (trim + upper-case) and validates; returns the clean value. */
    public static String normalise(String raw) {
        String v = raw == null ? "" : raw.trim().toUpperCase();
        if (v.isEmpty()) {
            throw new IllegalArgumentException("Please enter a receipt prefix.");
        }
        if (v.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("Prefix can be at most " + MAX_LENGTH + " characters.");
        }
        if (!VALID.matcher(v).matches()) {
            throw new IllegalArgumentException("Use letters A-Z and digits 0-9 only (no spaces, / or -).");
        }
        return v;
    }

    @Transactional
    public String setPrefix(Long schoolId, String raw) {
        if (schoolId == null) {
            throw new IllegalArgumentException("School is required.");
        }
        String value = normalise(raw);
        String key = configKey(schoolId);
        SystemConfig config = systemConfigRepository.findByConfigName(key)
                .orElseGet(() -> {
                    SystemConfig c = new SystemConfig();
                    c.setConfigName(key);
                    return c;
                });
        config.setConfigValue(value);
        config.setSchoolIds(String.valueOf(schoolId));
        config.setDescription("Receipt number prefix for school " + schoolId
                + " (receipts are numbered PREFIX/YEAR/SEQ). Set from the App Config > General tab.");
        systemConfigRepository.save(config);
        log.info("Receipt prefix set to {} for school {}", value, schoolId);
        return value;
    }

    /** Other schools already using this prefix (they share one number series). */
    public List<Long> otherSchoolsUsing(String prefix, Long schoolId) {
        if (prefix == null) return List.of();
        return systemConfigRepository.findByConfigNameStartingWith(CONFIG_KEY_PREFIX).stream()
                .filter(c -> prefix.equalsIgnoreCase(c.getConfigValue() == null ? "" : c.getConfigValue().trim()))
                .map(c -> c.getConfigName().substring(CONFIG_KEY_PREFIX.length()))
                .filter(id -> !id.equals(String.valueOf(schoolId)))
                .map(id -> { try { return Long.parseLong(id); } catch (NumberFormatException e) { return null; } })
                .filter(id -> id != null)
                .collect(Collectors.toList());
    }

    /** What the next receipt number would look like for this prefix (read-only, does not consume a number). */
    public String previewNextReceipt(String prefix) {
        if (prefix == null || prefix.isBlank()) return null;
        int year = Year.now().getValue();
        int next = receiptSequenceRepository.findByBranchCodeAndYear(prefix, year)
                .map(ReceiptSequence::getCurrentValue)
                .orElse(0) + 1;
        return String.format("%s/%d/%d", prefix, year, next);
    }

    /** The prefix the old name-based rule would have produced - offered as a suggestion only. */
    public static String legacyPrefixFor(String schoolName) {
        if (schoolName == null) return "";
        String lower = schoolName.toLowerCase();
        if (lower.contains("college")) return "UC";
        if (lower.contains("school")) return "US";
        if (lower.contains("sansthan")) return "DM";
        return "";
    }
}
