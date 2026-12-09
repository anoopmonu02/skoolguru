package com.smsweb.sms.dto;

import java.util.UUID;

/**
 * NEW (Data Health check). One Active student of the current school + session, with only the fields the data
 * health checks look at. Filled by a JPQL constructor expression in DataHealthQueryRepository. Read-only.
 */
public class DataHealthRowDto {

    private final Long academicStudentId;
    private final UUID studentUuid;
    private final String studentName;
    private final String fatherName;
    private final String mobile1;
    private final String gradeName;
    private final String sectionName;
    private final String mediumName;
    private final String srNo;
    private final String aadharNo;
    private final String penNo;
    private final String apaarId;
    private final Long familyAccountId;
    private final String familyMobile;
    private final String familyStatus;

    public DataHealthRowDto(Long academicStudentId, UUID studentUuid, String studentName, String fatherName,
                            String mobile1, String gradeName, String sectionName, String mediumName, String srNo,
                            String aadharNo, String penNo, String apaarId,
                            Long familyAccountId, String familyMobile, String familyStatus) {
        this.academicStudentId = academicStudentId;
        this.studentUuid = studentUuid;
        this.studentName = studentName;
        this.fatherName = fatherName;
        this.mobile1 = mobile1;
        this.gradeName = gradeName;
        this.sectionName = sectionName;
        this.mediumName = mediumName;
        this.srNo = srNo;
        this.aadharNo = aadharNo;
        this.penNo = penNo;
        this.apaarId = apaarId;
        this.familyAccountId = familyAccountId;
        this.familyMobile = familyMobile;
        this.familyStatus = familyStatus;
    }

    public Long getAcademicStudentId() { return academicStudentId; }
    public UUID getStudentUuid() { return studentUuid; }
    public String getStudentName() { return studentName; }
    public String getFatherName() { return fatherName; }
    public String getMobile1() { return mobile1; }
    public String getGradeName() { return gradeName; }
    public String getSectionName() { return sectionName; }
    public String getMediumName() { return mediumName; }
    public String getSrNo() { return srNo; }
    public String getAadharNo() { return aadharNo; }
    public String getPenNo() { return penNo; }
    public String getApaarId() { return apaarId; }
    public Long getFamilyAccountId() { return familyAccountId; }
    public String getFamilyMobile() { return familyMobile; }
    public String getFamilyStatus() { return familyStatus; }
}
