package com.smsweb.sms.models.fees;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/** NEW (fee dues reminder). Editable reminder / thank-you text per school, kind and language. Table: Flyway V9. */
@Entity
@Table(name = "fee_dues_message")
public class FeeDuesMessage {

    public static final String KIND_REMINDER = "REMINDER";
    public static final String KIND_THANKS = "THANKS";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "school_id", nullable = false)
    private Long schoolId;

    @Column(name = "kind", nullable = false, length = 20)
    private String kind;

    @Column(name = "lang", nullable = false, length = 5)
    private String lang;

    @Column(name = "title", nullable = false, length = 100)
    private String title;

    @Column(name = "body", nullable = false, length = 500)
    private String body;

    @Column(name = "updated_on")
    private LocalDateTime updatedOn;

    @PrePersist
    @PreUpdate
    void touch() {
        updatedOn = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getSchoolId() { return schoolId; }
    public void setSchoolId(Long v) { schoolId = v; }
    public String getKind() { return kind; }
    public void setKind(String v) { kind = v; }
    public String getLang() { return lang; }
    public void setLang(String v) { lang = v; }
    public String getTitle() { return title; }
    public void setTitle(String v) { title = v; }
    public String getBody() { return body; }
    public void setBody(String v) { body = v; }
}
