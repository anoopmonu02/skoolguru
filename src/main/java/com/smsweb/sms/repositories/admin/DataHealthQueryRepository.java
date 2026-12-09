package com.smsweb.sms.repositories.admin;

import com.smsweb.sms.dto.DataHealthRowDto;
import com.smsweb.sms.models.student.AcademicStudent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

/**
 * NEW (Data Health check). Read-only queries; nothing here writes. JpaRepository<AcademicStudent> only because
 * Spring Data needs a domain type (same pattern as FamilyMappingQueryRepository).
 */
public interface DataHealthQueryRepository extends JpaRepository<AcademicStudent, Long> {

    /** Every Active, not-migrated student of one school + session, ordered for display. */
    @Query("SELECT new com.smsweb.sms.dto.DataHealthRowDto(a.id, s.uuid, s.studentName, s.fatherName, s.mobile1, " +
           " g.gradeName, sec.sectionName, m.mediumName, a.classSrNo, s.aadharNo, s.penNo, s.apaarId, " +
           " fa.id, fa.mobile, fa.status) " +
           "FROM AcademicStudent a JOIN a.student s LEFT JOIN a.grade g LEFT JOIN a.section sec LEFT JOIN a.medium m " +
           " LEFT JOIN s.familyAccount fa " +
           "WHERE a.school.id = :schoolId AND a.academicYear.id = :yearId " +
           " AND UPPER(a.status) = 'ACTIVE' AND UPPER(s.status) = 'ACTIVE' " +
           " AND (a.isMigrated = false OR a.isMigrated IS NULL) " +
           "ORDER BY m.id, g.id, sec.sectionName, s.studentName")
    List<DataHealthRowDto> findActiveRows(@Param("schoolId") Long schoolId, @Param("yearId") Long yearId);

    /**
     * Family accounts (of the given ids) that have at least one parent-app sign-in record (refresh token, active
     * or old) for any of their children. Ids not returned have never signed in. Never call with an empty set.
     */
    @Query("SELECT DISTINCT t.academicStudent.student.familyAccount.id FROM MobileRefreshToken t " +
           "WHERE t.academicStudent.student.familyAccount.id IN :familyIds")
    List<Long> findFamiliesWithAppSignIn(@Param("familyIds") Collection<Long> familyIds);
}
