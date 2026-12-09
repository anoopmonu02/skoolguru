package com.smsweb.sms.controllers.admin;

import com.smsweb.sms.config.permission.CheckAccess;
import com.smsweb.sms.controllers.BaseController;
import com.smsweb.sms.models.admin.AcademicYear;
import com.smsweb.sms.models.admin.School;
import com.smsweb.sms.models.permission.AccessType;
import com.smsweb.sms.services.admin.DataHealthService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * NEW: Admin > Data Health (product differentiator #7). Read-only. School and session always come from the
 * logged-in session (BaseController), never from the request. Same roles as Family Mapping.
 */
@Controller
@RequestMapping("/admin/data-health")
@PreAuthorize("hasAnyRole('ROLE_ADMIN','ROLE_SUPERADMIN','ROLE_STAFF')")
public class DataHealthController extends BaseController {

    private static final Logger log = LoggerFactory.getLogger(DataHealthController.class);

    private final DataHealthService dataHealthService;

    public DataHealthController(DataHealthService dataHealthService) {
        this.dataHealthService = dataHealthService;
    }

    @CheckAccess(screen = "ADMIN_DATA_HEALTH", type = AccessType.VIEW)
    @GetMapping
    public String page(Model model) {
        model.addAttribute("page", "datatable");
        return "admin/data-health";
    }

    @CheckAccess(screen = "ADMIN_DATA_HEALTH", type = AccessType.VIEW)
    @GetMapping("/report")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> report(Model model) {
        Map<String, Object> res = new LinkedHashMap<>();
        try {
            School school = (School) model.getAttribute("school");
            AcademicYear year = (AcademicYear) model.getAttribute("academicYear");
            if (school == null || year == null) {
                res.put("error", "Unable to resolve current school / session.");
                return ResponseEntity.ok(res);
            }
            res.putAll(dataHealthService.report(school.getId(), year.getId()));
            res.put("schoolName", school.getSchoolName());
            res.put("session", year.getSessionFormat());
        } catch (Exception e) {
            log.error("Data health report failed", e);
            res.put("error", "Unable to build the report right now. Please try again.");
        }
        return ResponseEntity.ok(res);
    }
}
