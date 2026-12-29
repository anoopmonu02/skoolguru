package com.smsweb.sms.controllers.admin;

import com.smsweb.sms.models.admin.School;
import com.smsweb.sms.services.admin.MaintenanceModeService;
import com.smsweb.sms.services.admin.ReceiptPrefixConfigService;
import com.smsweb.sms.services.admin.SiblingDiscountConfigService;
import com.smsweb.sms.services.exam.ExamSettingsService;
import com.smsweb.sms.services.exam.PrintHeaderService;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * NEW controller (feature: Mobile App Maintenance Mode). Lets ROLE_ADMIN/ROLE_SUPERADMIN
 * take the mobile parent app offline for planned maintenance windows — with a custom
 * message shown on the app's maintenance screen — without a deployment or restart.
 *
 * Hard-locked with @PreAuthorize rather than the flexible @CheckAccess screen-
 * permission system — same precedent as Database Backup / Birthday Notification
 * Settings / Mobile Sessions Cleanup (small system-level admin utilities, not
 * business-data CRUD), and deliberately tighter than that precedent (ROLE_STAFF
 * excluded here) since taking the mobile app offline for every parent/school is
 * far more sensitive than a notification send-time.
 *
 * GET  /admin/app-config          - maintenance mode settings page
 * POST /admin/app-config/toggle   - flip maintenance mode on/off (AJAX)
 * POST /admin/app-config/message  - save the maintenance message shown to parents (AJAX)
 * POST /admin/app-config/general/receipt-prefix - save this branch's receipt number prefix (AJAX)
 */
@Controller
@RequestMapping("/admin/app-config")
@PreAuthorize("hasAnyRole('ROLE_ADMIN','ROLE_SUPERADMIN')")
public class AppConfigController {

    private static final Logger log = LoggerFactory.getLogger(AppConfigController.class);

    private final MaintenanceModeService maintenanceModeService;
    private final SiblingDiscountConfigService siblingDiscountConfigService;
    private final ReceiptPrefixConfigService receiptPrefixConfigService;

    private final PrintHeaderService printHeaderService;

    private final ExamSettingsService examSettingsService;

    public AppConfigController(ExamSettingsService examSettingsService,
                               PrintHeaderService printHeaderService,
                               MaintenanceModeService maintenanceModeService,
                               SiblingDiscountConfigService siblingDiscountConfigService,
                               ReceiptPrefixConfigService receiptPrefixConfigService) {
        this.examSettingsService = examSettingsService;
        this.printHeaderService = printHeaderService;
        this.maintenanceModeService = maintenanceModeService;
        this.siblingDiscountConfigService = siblingDiscountConfigService;
        this.receiptPrefixConfigService = receiptPrefixConfigService;
    }

    @GetMapping
    public String view(Model model, HttpSession session) {
        log.info("Inside app config settings page");
        model.addAttribute("maintenanceEnabled", maintenanceModeService.isEnabled());
        model.addAttribute("maintenanceMessage", maintenanceModeService.getMessage());
        model.addAttribute("lastUpdated", maintenanceModeService.getLastUpdated());

        // Discount tab - per-school setting. School comes from the session only (never from the request).
        // A login with no school (e.g. a super admin not tied to one) sees a notice instead of the form.
        School school = (School) session.getAttribute("school");
        model.addAttribute("discountSchoolAvailable", school != null);
        model.addAttribute("discountSchoolName", school != null ? school.getSchoolName() : "");
        model.addAttribute("siblingDiscountAllowed",
                school != null ? siblingDiscountConfigService.getAllowedPerGroup(school.getId())
                               : SiblingDiscountConfigService.DEFAULT_ALLOWED);
        model.addAttribute("siblingDiscountMin", SiblingDiscountConfigService.MIN_ALLOWED);
        model.addAttribute("siblingDiscountMax", SiblingDiscountConfigService.MAX_ALLOWED);

        // Examination tab - this branch's exam settings.
        if (school != null) {
            model.addAttribute("examSettings", examSettingsService.load(school.getId()));
            model.addAttribute("examMonths", ExamSettingsService.MONTHS);
        }

        // General tab - school profile (report header) of this branch.
        if (school != null) {
            model.addAttribute("schoolProfile", printHeaderService.form(school.getId()));
            model.addAttribute("schoolProfilePreview", printHeaderService.view(school.getId(), false));
            model.addAttribute("schoolProfileOwnLogo", printHeaderService.hasOwnLogo(school.getId()));
            model.addAttribute("schoolProfileHasStamp", printHeaderService.stamp(school.getId()).isPresent());
        }

        // General tab - receipt prefix for this branch (school from session only).
        String receiptPrefix = school != null ? receiptPrefixConfigService.getPrefix(school.getId()).orElse(null) : null;
        model.addAttribute("receiptPrefix", receiptPrefix);
        model.addAttribute("receiptPrefixConfigured", receiptPrefix != null);
        model.addAttribute("receiptPrefixSuggestion",
                school != null ? ReceiptPrefixConfigService.legacyPrefixFor(school.getSchoolName()) : "");
        model.addAttribute("receiptPrefixMaxLength", ReceiptPrefixConfigService.MAX_LENGTH);
        model.addAttribute("receiptNextPreview", receiptPrefixConfigService.previewNextReceipt(receiptPrefix));
        model.addAttribute("receiptYear", java.time.Year.now().getValue());
        return "admin/appConfig";
    }

    @com.smsweb.sms.services.audit.AuditMoney(action = "SIBLING_DISCOUNT_SETTING")
    @PostMapping("/discount/sibling-allowed")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> setSiblingDiscountAllowed(@RequestParam("value") String value, HttpSession session) {
        log.info("Inside set sibling discount allowed per group");
        Map<String, Object> result = new LinkedHashMap<>();
        // School is taken from the logged-in session only, so one school's admin can never write another school's setting.
        School school = (School) session.getAttribute("school");
        if (school == null) {
            result.put("error", "No school is linked to your login, so this setting can't be saved.");
            return ResponseEntity.badRequest().body(result);
        }
        int parsed;
        try {
            parsed = Integer.parseInt(value == null ? "" : value.trim());
        } catch (NumberFormatException e) {
            result.put("error", "Please enter a whole number.");
            return ResponseEntity.badRequest().body(result);
        }
        if (parsed < SiblingDiscountConfigService.MIN_ALLOWED || parsed > SiblingDiscountConfigService.MAX_ALLOWED) {
            result.put("error", "Value must be between " + SiblingDiscountConfigService.MIN_ALLOWED
                    + " and " + SiblingDiscountConfigService.MAX_ALLOWED + ".");
            return ResponseEntity.badRequest().body(result);
        }
        try {
            siblingDiscountConfigService.setAllowedPerGroup(school.getId(), parsed);
            result.put("success", true);
            result.put("value", parsed);
            result.put("message", "Saved. Up to " + parsed + (parsed == 1 ? " student" : " students")
                    + " per sibling group can get the sibling discount.");
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            log.error("Failed to update sibling discount allowed-per-group", e);
            result.put("error", "Could not save — please try again.");
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(result);
        }
    }

    @PostMapping("/general/receipt-prefix")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> setReceiptPrefix(@RequestParam("value") String value, HttpSession session) {
        log.info("Inside set receipt prefix");
        Map<String, Object> result = new LinkedHashMap<>();
        // School is taken from the logged-in session only, so one branch's admin can never write another branch's prefix.
        School school = (School) session.getAttribute("school");
        if (school == null) {
            result.put("error", "No school is linked to your login, so this setting can't be saved.");
            return ResponseEntity.badRequest().body(result);
        }
        String clean;
        try {
            clean = ReceiptPrefixConfigService.normalise(value);
        } catch (IllegalArgumentException e) {
            result.put("error", e.getMessage());
            return ResponseEntity.badRequest().body(result);
        }
        try {
            receiptPrefixConfigService.setPrefix(school.getId(), clean);
            List<Long> shared = receiptPrefixConfigService.otherSchoolsUsing(clean, school.getId());
            result.put("success", true);
            result.put("value", clean);
            result.put("nextPreview", receiptPrefixConfigService.previewNextReceipt(clean));
            result.put("sharedWithOtherBranches", !shared.isEmpty());
            result.put("message", "Saved. New receipts will be numbered " + clean + "/YEAR/NUMBER.");
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            log.error("Failed to update receipt prefix", e);
            result.put("error", "Could not save — please try again.");
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(result);
        }
    }

    @PostMapping("/toggle")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> toggle(@RequestParam boolean enabled) {
        log.info("Inside app config toggle - enabled={}", enabled);
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            maintenanceModeService.setEnabled(enabled);
            result.put("success", true);
            result.put("enabled", enabled);
            result.put("message", enabled
                    ? "Maintenance mode is now ON — the mobile app is offline for parents."
                    : "Maintenance mode is now OFF — the mobile app is back online.");
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            log.error("Could not toggle maintenance mode", e);
            result.put("error", "Could not save — please try again.");
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(result);
        }
    }

    @PostMapping("/message")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> saveMessage(@RequestParam String message) {
        log.info("Inside app config saveMessage");
        Map<String, Object> result = new LinkedHashMap<>();
        if (message == null || message.isBlank()) {
            result.put("error", "Please enter a message.");
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(result);
        }
        if (message.length() > 255) {
            result.put("error", "Message is too long (max 255 characters).");
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(result);
        }
        try {
            maintenanceModeService.setMessage(message);
            result.put("success", true);
            result.put("message", "Maintenance message saved.");
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            log.error("Could not save maintenance message", e);
            result.put("error", "Could not save — please try again.");
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(result);
        }
    }
}
