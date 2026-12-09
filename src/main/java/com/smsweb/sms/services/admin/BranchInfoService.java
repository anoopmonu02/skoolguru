package com.smsweb.sms.services.admin;

import com.smsweb.sms.models.admin.School;
import com.smsweb.sms.repositories.admin.SchoolRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * NEW (Stage 1, branch rule R4). One installation = one customer with one or several branches (schools).
 * Screens and settings that only make sense with several branches (shared email account switch, "affects all
 * branches" warnings, Mid Session Migration) ask this service.
 *
 * The school list is cached for 60 seconds (the schedulers ask on every tick), so adding or closing a branch takes
 * effect within a minute.
 * Fails safe: if the count cannot be read, it reports "several branches", which shows the full, explicit UI.
 */
@Service
public class BranchInfoService {

    private static final Logger log = LoggerFactory.getLogger(BranchInfoService.class);

    private static final long CACHE_MILLIS = 60_000L;

    private final SchoolRepository schoolRepository;
    private volatile List<School> cached;
    private volatile long cachedAt;

    public BranchInfoService(SchoolRepository schoolRepository) {
        this.schoolRepository = schoolRepository;
    }

    /** Active branches of this installation. A blank status counts as active (the entity default is "active"). */
    private List<School> activeSchools() {
        List<School> c = cached;
        if (c != null && System.currentTimeMillis() - cachedAt < CACHE_MILLIS) {
            return c;
        }
        c = schoolRepository.findAll().stream()
                .filter(s -> s.getStatus() == null || s.getStatus().isBlank() || "active".equalsIgnoreCase(s.getStatus().trim()))
                .toList();
        cached = c;
        cachedAt = System.currentTimeMillis();
        return c;
    }

    /** True when the installation has more than one active branch. Read error: true (safe side). */
    public boolean isMultiBranch() {
        try {
            return activeSchools().size() > 1;
        } catch (RuntimeException e) {
            log.warn("Could not count branches, treating the installation as multi-branch", e);
            return true;
        }
    }

    /** The id of the only active branch, or null when there are several (or none, or the count failed). */
    public Long soleSchoolId() {
        try {
            List<School> schools = activeSchools();
            return schools.size() == 1 ? schools.get(0).getId() : null;
        } catch (RuntimeException e) {
            log.warn("Could not read the branch list", e);
            return null;
        }
    }
}
