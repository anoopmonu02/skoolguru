package com.smsweb.sms.repositories.audit;

import com.smsweb.sms.models.audit.AuditLog;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Date;
import java.util.List;

/** Insert-only by convention: only AuditLogService.save writes; the viewer only reads. */
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    /** Audit Log viewer. schoolId null = all branches (super admin only). Newest first. */
    @Query("SELECT a FROM AuditLog a WHERE (:schoolId IS NULL OR a.schoolId = :schoolId) " +
           "AND a.createdAt >= :from AND a.createdAt < :to " +
           "AND (:action IS NULL OR a.action = :action) " +
           "AND (:outcome IS NULL OR a.outcome = :outcome) " +
           "AND (:username IS NULL OR LOWER(a.username) LIKE LOWER(CONCAT('%', :username, '%'))) " +
           "ORDER BY a.id DESC")
    List<AuditLog> search(@Param("schoolId") Long schoolId, @Param("from") Date from, @Param("to") Date to,
                          @Param("action") String action, @Param("outcome") String outcome,
                          @Param("username") String username, Pageable pageable);

    /** Dashboard cards: count per action and outcome in the range (same branch rule as search). */
    @Query("SELECT a.action, a.outcome, COUNT(a) FROM AuditLog a WHERE (:schoolId IS NULL OR a.schoolId = :schoolId) " +
           "AND a.createdAt >= :from AND a.createdAt < :to GROUP BY a.action, a.outcome")
    List<Object[]> countByActionAndOutcome(@Param("schoolId") Long schoolId, @Param("from") Date from, @Param("to") Date to);

    @Query("SELECT DISTINCT a.action FROM AuditLog a ORDER BY a.action")
    List<String> findDistinctActions();
}
