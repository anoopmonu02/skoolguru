package com.smsweb.sms.controllers.employee;

import com.smsweb.sms.config.permission.CheckAccess;
import com.smsweb.sms.models.permission.AccessType;
import com.smsweb.sms.controllers.BaseController;
import com.smsweb.sms.exceptions.FileFormatException;
import com.smsweb.sms.exceptions.FileSizeLimitExceededException;
import com.smsweb.sms.exceptions.UniqueConstraintsException;
import com.smsweb.sms.models.Users.Employee;
import com.smsweb.sms.models.Users.UserEntity;
import com.smsweb.sms.models.admin.AcademicYear;
import com.smsweb.sms.models.admin.School;
import com.smsweb.sms.models.student.Student;
import com.smsweb.sms.services.Employee.EmployeeService;
import com.smsweb.sms.services.admin.SchoolService;
import com.smsweb.sms.services.users.UserService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@PreAuthorize("hasAnyRole('ROLE_ADMIN','ROLE_SUPERADMIN','ROLE_STAFF')")
@Controller
@RequestMapping("/employee")
public class EmployeeController extends BaseController {
    Logger log = LoggerFactory.getLogger(EmployeeController.class);

    // Lets an admin password reset unlock the account at once (see resetPassword below).
    @org.springframework.beans.factory.annotation.Autowired
    private com.smsweb.sms.services.security.LoginThrottleService loginThrottleService;
    private final String FORMAT_PREFIX = "ddMMyyyyhhmmss";
    private final UserService userService;
    @Value("${employee.image.storage.path}")
    private String employeeImageDirectory;
    private final EmployeeService employeeService;
    private final SchoolService schoolService;


    public EmployeeController(EmployeeService employeeService, SchoolService schoolService, UserService userService) {
        this.employeeService = employeeService;
        this.schoolService = schoolService;
        this.userService = userService;
    }

    @CheckAccess(screen = "EMPLOYEE", type = AccessType.VIEW)
    @GetMapping("/employee-list")
    public String getEmployeeList(Model model){
        log.info("Inside getEmployeeList");
        List<Employee> employees = null;
        School school = (School)model.getAttribute("school");
        if(isSuperAdminLoggedIn()){
            employees = employeeService.getAllEmployees();
        } else{
            employees = employeeService.getAllActiveEmployees(school.getId());
        }
        // Stat-tile row on the Employee List page (Total / Designations / New this
        // month) - all derived from the `employees` list already fetched above, no
        // extra queries. Employee has no working "inactive" concept anywhere in the
        // codebase (unlike Student), so the 3rd tile deliberately shows a count of
        // distinct designations in use instead of an inactive count that would be
        // permanently stuck at 0.
        int totalEmployeesCount = employees.size();
        long distinctDesignationsCount = employees.stream()
                .map(Employee::getDesignation)
                .filter(d -> d != null && !d.isBlank())
                .map(String::trim)
                .distinct()
                .count();
        java.util.Calendar nowCal = java.util.Calendar.getInstance();
        int curMonth = nowCal.get(java.util.Calendar.MONTH);
        int curYear = nowCal.get(java.util.Calendar.YEAR);
        long newThisMonthCount = employees.stream()
                .filter(e -> e.getCreationDate() != null)
                .filter(e -> {
                    java.util.Calendar c = java.util.Calendar.getInstance();
                    c.setTime(e.getCreationDate());
                    return c.get(java.util.Calendar.MONTH) == curMonth && c.get(java.util.Calendar.YEAR) == curYear;
                })
                .count();

        model.addAttribute("employees", employees);
        model.addAttribute("hasEmployee", !employees.isEmpty());
        model.addAttribute("totalEmployeesCount", totalEmployeesCount);
        model.addAttribute("distinctDesignationsCount", distinctDesignationsCount);
        model.addAttribute("newThisMonthCount", newThisMonthCount);
        model.addAttribute("page", "datatable");
        log.debug("Total employees - "+employees.size());
        return "employee/employee";
    }

    @CheckAccess(screen = "EMPLOYEE", type = AccessType.CREATE)
    @GetMapping("/employee-add")
    public String getAddEmployeeForm(Model model) {
        log.info("Inside getAddEmployeeForm");
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean isSuperAdmin = auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_SUPERADMIN"));
        boolean isAdmin = auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        Employee employee = new Employee();
        employee.setUserEntity(new UserEntity());
        model.addAttribute("employee", employee);
        if (isSuperAdmin) {
            model.addAttribute("superUserLogin", true);
            model.addAttribute("schools", schoolService.getAllSchools());
        }
        if (isAdmin) {
            School school = (School) model.getAttribute("school");
            model.addAttribute("empschool", school);
            employee.setSchool(school);
            model.addAttribute("adminLogin", true);
        }

        // Create a new Employee object and initialize its UserEntity
        //Employee employee = new Employee();
        //employee.setUserEntity(new UserEntity()); // Assuming UserEntity is now part of Employee

        // Add the Employee object to the model
        //model.addAttribute("employee", employee);
        /*try{
            if(isSuperAdminLoggedIn()){
                model.addAttribute("superUserLogin", true);
                model.addAttribute("schools", schoolService.getAllSchools());
            }
            if(isAdminLogin()){
                School school = (School)model.getAttribute("school");
                model.addAttribute("empschool", school);
                employee.setSchool(school);
                model.addAttribute("adminLogin", true);
            }
            //TODO - if admin logged in then get the value of school
        }catch(Exception e){
            log.error("Unexpected error in EmployeeController.getAddEmployeeForm", e);
        }*/

        return "employee/add-employee";
    }

    private boolean isSuperAdminLoggedIn(){
        try{
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            String username = authentication.getName(); // Get logged-in username
            if(authentication.getAuthorities().stream()
                    .anyMatch(a -> a.getAuthority().equals("ROLE_SUPERADMIN"))){
                return true;
            }
        }catch(Exception e){
            log.error("Unexpected error in EmployeeController.isSuperAdminLoggedIn", e);
        }
        return false;
    }
    private boolean isAdminLogin(){
        try{
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication != null && authentication.isAuthenticated()) {
                // Check if the user has the "ROLE_ADMIN"
                return authentication.getAuthorities().stream()
                        .anyMatch(grantedAuthority -> grantedAuthority.getAuthority().equals("ROLE_ADMIN"));
            }
            return false;
        }catch(Exception e){
            log.error("Unexpected error in EmployeeController.isAdminLogin", e);
        }
        return false;
    }

    @CheckAccess(screen = "EMPLOYEE", type = AccessType.CREATE)
    @PostMapping("/employee-save")
    public String saveEmployee(@Valid @ModelAttribute("employee")Employee employee, BindingResult result, Model model, RedirectAttributes redirectAttributes,
                               @RequestParam("customerPic") MultipartFile customerPic){
        log.info("Inside saveEmployee");
        String returnStr = "/employee/add-employee";
        Employee existingEmployee = null;

        try {
            if(employee.getUuid()!=null){
                existingEmployee = employeeService.getEmployeeByUUID(employee.getUuid()).orElse(null);
                returnStr = "employee/edit-employee";
            }

        } catch (Exception e) {
            log.error("Unexpected error in EmployeeController.saveEmployee", e);
            existingEmployee = null;
        }
        if(result.hasErrors()){
            model.addAttribute("error", result.getFieldError());
            return returnStr;
        }
        SimpleDateFormat sf = new SimpleDateFormat(FORMAT_PREFIX);
        String fileNameOrSchoolCode = sf.format(new Date());
        try{
            School school = isSuperAdminLoggedIn()
                    ? schoolService.getSchoolById(employee.getSchool().getId()).get()
                    : (School) model.getAttribute("school");
            if (existingEmployee != null && !ofMyBranch(existingEmployee, model)) {
                throw new IllegalStateException("You do not have access to that employee.");
            }
            // The record to change is decided by the uuid above, never by a posted id.
            employee.setId(existingEmployee == null ? null : existingEmployee.getId());
            employee.setSchool(school);
            /*if(existingEmployee!=null){
                employee.setUpdatedBy(userService.getLoggedInUser().getUsername());
            }
            else{
                employee.setCreatedBy(userService.getLoggedInUser().getUsername());
            }*/
            Employee emp = employeeService.saveEmployee(employee, customerPic, fileNameOrSchoolCode, existingEmployee);
            String msg = "Employee: " + employee.getEmployeeName() + " saved successfully";
            if (existingEmployee != null) {
                msg = "Employee: " + employee.getEmployeeName() + " updated successfully";
            }
            redirectAttributes.addFlashAttribute("success", msg);
            return "redirect:/employee/employee-list";
        } catch(FileFormatException ffe){
            model.addAttribute("error", ffe.getMessage());
            log.error("Unexpected error in EmployeeController.saveEmployee", ffe);
            return returnStr;
        } catch(FileSizeLimitExceededException ffle){
            model.addAttribute("error", ffle.getMessage());
            log.error("Unexpected error in EmployeeController.saveEmployee", ffle);
            return returnStr;
        } catch(UniqueConstraintsException ue){
            model.addAttribute("error", ue.getMessage());
            log.error("Unexpected error in EmployeeController.saveEmployee", ue);
            return returnStr;
        } catch(Exception ex){
            model.addAttribute("error", "Error in saving employee!"+ex.getMessage());
            redirectAttributes.addFlashAttribute("error", "Error in saving employee!"+ex.getMessage());
            log.error("Unexpected error in EmployeeController.saveEmployee", ex);
            return returnStr;
        }
    }

    @CheckAccess(screen = "EMPLOYEE", type = AccessType.EDIT)
    @GetMapping("/employee-edit/{uuid}")
    public String editEmployeeForm(@PathVariable("uuid") UUID uuid, Model model, RedirectAttributes redirectAttributes) {
        log.info("Inside editEmployeeForm");
        try {
            Optional<Employee> employeeOptional = employeeService.getEmployeeByUUID(uuid);
            if (employeeOptional.isEmpty() || !ofMyBranch(employeeOptional.get(), model)) {
                School school = (School)model.getAttribute("school");
                redirectAttributes.addFlashAttribute("error", "Employee not found");
                List<Employee> employees = employeeService.getAllActiveEmployees(school.getId());
                model.addAttribute("employees", employees);
                model.addAttribute("hasEmployee", !employees.isEmpty());
                model.addAttribute("page", "datatable");
                return "redirect:/employee/employee-list";
            }
            Employee employee = employeeOptional.get();
            model.addAttribute("employee", employee);
            return "employee/edit-employee";
        } catch (Exception e) {
            log.error("Error fetching employee", e);
            redirectAttributes.addFlashAttribute("error", "An error occurred while fetching the employee.");
            return "redirect:/employee/employee-list";
        }
    }


    // ── Employee List "Reset Password" button ────────────────────────────────
    // ROLE_ADMIN/ROLE_SUPERADMIN only — deliberately narrower than the class-level
    // @PreAuthorize above (which also allows ROLE_STAFF to view this list), and
    // deliberately NOT using the finer-grained @CheckAccess/AppScreen system this
    // controller otherwise uses, matching the precedent set by the Mobile Users
    // admin screen's own reset-password button (same shape of feature).

    @PreAuthorize("hasAnyRole('ROLE_ADMIN','ROLE_SUPERADMIN')")
    @GetMapping("/generate-password")
    @ResponseBody
    public ResponseEntity<?> generatePassword() {
        log.info("Inside employee generate temp password");
        return ResponseEntity.ok(Map.of("password", employeeService.generateTempPassword()));
    }

    @PreAuthorize("hasAnyRole('ROLE_ADMIN','ROLE_SUPERADMIN')")
    @PostMapping("/{uuid}/reset-password")
    @ResponseBody
    public ResponseEntity<?> resetPassword(@PathVariable("uuid") UUID uuid, @RequestBody Map<String, String> payload, Model model) {
        log.info("Inside employee reset password - uuid={}", uuid);
        try {
            String newPassword = payload != null ? payload.get("newPassword") : null;
            if (newPassword == null || newPassword.trim().length() < 6) {
                return ResponseEntity.badRequest().body(Map.of("error", "Password must be at least 6 characters."));
            }
            Employee employee = employeeService.getEmployeeByUUID(uuid).orElse(null);
            if (employee == null || !ofMyBranch(employee, model)) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "Employee not found."));
            }
            // Self-reset is blocked server-side too (the button is already hidden for
            // this row in the UI, but that alone doesn't stop a direct API call) —
            // an admin/superadmin resetting their own password must use
            // /auth/change-password instead, which requires their current password.
            String loggedInUsername = SecurityContextHolder.getContext().getAuthentication().getName();
            if (employee.getUserEntity() != null && loggedInUsername != null
                    && loggedInUsername.equals(employee.getUserEntity().getUsername())) {
                return ResponseEntity.badRequest().body(Map.of("error",
                        "You can't reset your own password here — use Change Password from your profile menu instead."));
            }
            employeeService.adminResetPassword(employee, newPassword.trim());
            try {
                if (employee.getUserEntity() != null) {
                    loginThrottleService.clear(com.smsweb.sms.services.security.LoginThrottleService.Channel.WEB,
                            employee.getUserEntity().getUsername());
                }
            } catch (RuntimeException e) {
                log.warn("Password was reset but the sign-in lock could not be cleared: {}", e.getMessage());
            }
            return ResponseEntity.ok(Map.of("success", true));
        } catch (Exception e) {
            log.error("Failed to reset password for employee uuid={}", uuid, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Reset failed: " + e.getMessage()));
        }
    }

    @CheckAccess(screen = "EMPLOYEE", type = AccessType.VIEW)
    @GetMapping("/images/{filename}")
    public ResponseEntity<Resource> getImage(@PathVariable("filename") String filename) {
        log.info("Inside getImage");

        // Strip everything except letters, digits, spaces, hyphens, underscores, and dots.
        // Blocks path traversal attempts like ../../etc/passwd or %2F encoded variants,
        // while allowing spaces — FileHandleHelper.sanitizeFileName() keeps spaces in
        // saved filenames (e.g. from an original name like "Screenshot ... AM.png"),
        // so this must accept the same character set or legitimate files 404.
        String safeName = filename.replaceAll("[^a-zA-Z0-9._ -]", "");
        if (safeName.isBlank()) {
            return ResponseEntity.badRequest().build();
        }

        try {
            File base = new File(employeeImageDirectory).getCanonicalFile();
            File file = new File(base, safeName).getCanonicalFile();

            // Double-lock: even if the sanitised name somehow resolves outside the
            // images folder, the canonical path check blocks it.
            if (!file.getPath().startsWith(base.getPath() + File.separator)) {
                log.warn("Path traversal attempt blocked: requested={} resolved={}", filename, file.getPath());
                return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
            }

            if (!file.exists()) {
                return ResponseEntity.notFound().build();
            }

            return ResponseEntity.ok(new FileSystemResource(file));

        } catch (IOException e) {
            log.error("Error resolving employee image path: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    // Soft-delete: sets Employee.status to Inactive (nothing is hard-deleted -
    // matches StudentController#deleteStudent's convention). Was previously a
    // @PostMapping with no {uuid} path variable and an empty body, while the
    // template linked to a GET URL with a uuid segment - the two could never
    // have matched, so this endpoint was unreachable and did nothing even when
    // reached. Now a real @PostMapping("/employee-delete/{uuid}"), matching
    // the URL the confirmation-modal form now submits to. POST (not GET) so
    // this state-changing action is covered by Spring Security's CSRF check,
    // same fix applied to StudentController#deleteStudent alongside this one.
    @CheckAccess(screen = "EMPLOYEE", type = AccessType.DELETE)
    @PostMapping("/employee-delete/{uuid}")
    public String deleteEmployee(@PathVariable("uuid") UUID uuid, Model model, RedirectAttributes redirectAttributes){
        log.info("Inside deleteEmployee");
        Employee target = employeeService.getEmployeeByUUID(uuid).orElse(null);
        if (target == null || !ofMyBranch(target, model)) {
            redirectAttributes.addFlashAttribute("error", "Employee not found");
            return "redirect:/employee/employee-list";
        }
        String msg = employeeService.deleteEmployee(uuid);
        if(msg.contains("success")){
            redirectAttributes.addFlashAttribute("success", msg.split("#####")[1]);
        } else {
            redirectAttributes.addFlashAttribute("error", msg.split("#####")[1]);
        }
        return "redirect:/employee/employee-list";
    }

    /** Super admin works with every branch; everyone else only with their own. */
    private boolean ofMyBranch(Employee employee, Model model) {
        School school = (School) model.getAttribute("school");
        return isSuperAdminLoggedIn() || (school != null && employee.getSchool() != null
                && employee.getSchool().getId().equals(school.getId()));
    }

}
