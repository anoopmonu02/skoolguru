package com.smsweb.sms.repositories.fees;

import com.smsweb.sms.models.fees.FeeDuesReminderLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface FeeDuesReminderLogRepository extends JpaRepository<FeeDuesReminderLog, Long> {

    List<FeeDuesReminderLog> findAllByMonthMasterIdAndAcademicStudentIdIn(Long monthMasterId, Collection<Long> academicStudentIds);

    /** Reminded students that have not been thanked yet (recent rows only, so the daily check stays small). */
    @Query("SELECT l FROM FeeDuesReminderLog l WHERE l.schoolId = :schoolId AND l.academicYearId = :yearId " +
           "AND l.thankedOn IS NULL AND l.lastSentOn IS NOT NULL AND l.lastSentOn >= :since")
    List<FeeDuesReminderLog> findOpenForThanks(@Param("schoolId") Long schoolId, @Param("yearId") Long yearId,
                                               @Param("since") LocalDate since);

    /** Classes (medium, grade, section ids) that have Active, not-migrated students in this school + session. */
    @Query("SELECT DISTINCT a.medium.id, a.grade.id, a.section.id FROM AcademicStudent a " +
           "WHERE a.school.id = :schoolId AND a.academicYear.id = :yearId AND UPPER(a.status) = 'ACTIVE' " +
           "AND (a.isMigrated = false OR a.isMigrated IS NULL)")
    List<Object[]> findActiveClasses(@Param("schoolId") Long schoolId, @Param("yearId") Long yearId);

    /** Which of these students have at least one parent-app device registered (so a push can reach them). */
    @Query("SELECT DISTINCT t.academicStudent.id FROM FcmDeviceToken t WHERE t.academicStudent.id IN :ids")
    List<Long> findStudentsWithDevice(@Param("ids") Collection<Long> ids);
}
