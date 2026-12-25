package com.smsweb.sms.services.audit;

import com.smsweb.sms.models.audit.AuditLog;
import com.smsweb.sms.models.Users.UserEntity;
import com.smsweb.sms.repositories.audit.AuditLogRepository;
import com.smsweb.sms.repositories.users.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;

/**
 * Writes audit_log rows. Insert-only, in its OWN transaction (REQUIRES_NEW), and it never throws:
 * a problem writing the audit row is logged as "AUDIT-WRITE-FAILED" and the money operation it
 * describes is never affected.
 */
@Service
public class AuditLogService {

    private static final Logger log = LoggerFactory.getLogger(AuditLogService.class);

    private final AuditLogRepository repository;
    private final UserRepository userRepository;

    public AuditLogService(AuditLogRepository repository, UserRepository userRepository) {
        this.repository = repository;
        this.userRepository = userRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(AuditLog entry) {
        try {
            if (entry.getCreatedAt() == null) entry.setCreatedAt(new Date());
            if (entry.getUserId() == null && entry.getUsername() != null) {
                UserEntity u = userRepository.findByUsername(entry.getUsername());
                if (u != null) entry.setUserId(u.getId());
            }
            entry.setOldValue(cut(entry.getOldValue(), 60_000));
            entry.setNewValue(cut(entry.getNewValue(), 60_000));
            entry.setReason(cut(entry.getReason(), 500));
            repository.save(entry);
        } catch (RuntimeException e) {
            log.error("AUDIT-WRITE-FAILED action={} entity={}#{} user={} outcome={}",
                    entry.getAction(), entry.getEntityType(), entry.getEntityId(), entry.getUsername(), entry.getOutcome(), e);
        }
    }

    private static String cut(String v, int max) {
        return v == null || v.length() <= max ? v : v.substring(0, max) + "...(cut)";
    }
}
