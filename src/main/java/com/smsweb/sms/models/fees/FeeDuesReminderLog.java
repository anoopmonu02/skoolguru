package com.smsweb.sms.models.fees;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** NEW (fee dues reminder). One row per student and reminded month. Table: Flyway V9. */
@Entity
@Table(name = "fee_dues_reminder_log")
public class FeeDuesReminderLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "school_id", nullable = false)
    private Long schoolId;

    @Column(name = "academic_year_id", nullable = false)
    private Long academicYearId;

    @Column(name = "academic_student_id", nullable = false)
    private Long academicStudentId;

    @Column(name = "month_master_id", nullable = false)
    private Long monthMasterId;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(name = "reminders_sent", nullable = false)
    private int remindersSent;

    @Column(name = "last_sent_on")
    private LocalDate lastSentOn;

    @Column(name = "last_amount", precision = 12, scale = 2)
    private BigDecimal lastAmount;

    @Column(name = "thanked_on")
    private LocalDate thankedOn;

    @Column(name = "created_on")
    private LocalDateTime createdOn;

    @Column(name = "updated_on")
    private LocalDateTime updatedOn;

    @PrePersist
    void onCreate() {
        createdOn = LocalDateTime.now();
        updatedOn = createdOn;
    }

    @PreUpdate
    void onUpdate() {
        updatedOn = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getSchoolId() { return schoolId; }
    public void setSchoolId(Long v) { schoolId = v; }
    public Long getAcademicYearId() { return academicYearId; }
    public void setAcademicYearId(Long v) { academicYearId = v; }
    public Long getAcademicStudentId() { return academicStudentId; }
    public void setAcademicStudentId(Long v) { academicStudentId = v; }
    public Long getMonthMasterId() { return monthMasterId; }
    public void setMonthMasterId(Long v) { monthMasterId = v; }
    public LocalDate getDueDate() { return dueDate; }
    public void setDueDate(LocalDate v) { dueDate = v; }
    public int getRemindersSent() { return remindersSent; }
    public void setRemindersSent(int v) { remindersSent = v; }
    public LocalDate getLastSentOn() { return lastSentOn; }
    public void setLastSentOn(LocalDate v) { lastSentOn = v; }
    public BigDecimal getLastAmount() { return lastAmount; }
    public void setLastAmount(BigDecimal v) { lastAmount = v; }
    public LocalDate getThankedOn() { return thankedOn; }
    public void setThankedOn(LocalDate v) { thankedOn = v; }
}
