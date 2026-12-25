package com.smsweb.sms.models.audit;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.util.Date;

/** One money change (or attempt). Insert-only: see AuditLogService. Table created by Flyway V12. */
@Getter
@Setter
@Entity
@Table(name = "audit_log")
public class AuditLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Temporal(TemporalType.TIMESTAMP)
    private Date createdAt;

    @Column(name = "school_id", updatable = false)        private Long schoolId;
    @Column(name = "academic_year_id", updatable = false) private Long academicYearId;
    @Column(name = "user_id", updatable = false)          private Long userId;
    @Column(name = "username", length = 100, updatable = false)  private String username;
    @Column(name = "user_role", length = 255, updatable = false) private String userRole;
    @Column(name = "action", length = 60, nullable = false, updatable = false) private String action;
    @Column(name = "entity_type", length = 60, updatable = false) private String entityType;
    @Column(name = "entity_id", updatable = false)        private Long entityId;
    @Column(name = "student_id", updatable = false)       private Long studentId;
    @Column(name = "old_value", columnDefinition = "mediumtext", updatable = false) private String oldValue;
    @Column(name = "new_value", columnDefinition = "mediumtext", updatable = false) private String newValue;
    @Column(name = "reason", length = 500, updatable = false)    private String reason;
    @Column(name = "outcome", length = 20, nullable = false, updatable = false) private String outcome;
    @Column(name = "ip_address", length = 64, updatable = false)  private String ipAddress;
    @Column(name = "user_agent", length = 512, updatable = false) private String userAgent;
    @Column(name = "device_type", length = 20, updatable = false) private String deviceType;
    /** First 16 hex chars of SHA-256(session id): groups actions of one login session. */
    @Column(name = "session_ref", length = 16, updatable = false) private String sessionRef;
}
