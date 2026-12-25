package com.smsweb.sms.models.Users;

import com.fasterxml.jackson.annotation.JsonManagedReference;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.smsweb.sms.models.student.Student;
import com.smsweb.sms.services.security.SensitiveDataConverter;
import com.smsweb.sms.services.security.UserEmailHashListener;
import jakarta.persistence.*;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Entity
@EntityListeners(UserEmailHashListener.class) // keeps emailHash in step with email
@Table(name = "users", uniqueConstraints = {
        @UniqueConstraint(columnNames = "username")
})
public class UserEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "username", nullable = false, unique = true)
    private String username;

    // Encrypted in the database (Dec 2026); decrypted automatically on read.
    @Convert(converter = SensitiveDataConverter.class)
    @Column(name = "email", nullable = false, length = 512)
    private String email;

    /**
     * One-way fingerprint of the lower-cased email (SensitiveDataCipher.searchHash). The email
     * itself is encrypted with a random IV and can't be searched, so every "find user by email"
     * (forgot password, duplicate / availability checks) looks up this column instead.
     * Set by UserEmailHashListener on every insert/update; never set it by hand.
     */
    @Column(name = "email_hash", length = 64)
    @com.fasterxml.jackson.annotation.JsonIgnore
    private String emailHash;

    @Column(name = "password", nullable = false)
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String password;

    @Column(nullable = false)
    private Boolean enabled = true;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
            name = "user_roles",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id")
    )
    private List<Roles> roles = new ArrayList<>();

    @OneToOne(mappedBy = "userEntity", fetch = FetchType.LAZY)
    @JsonManagedReference("employee-user")
    private Employee employee;

    @OneToOne(mappedBy = "userEntity", fetch = FetchType.LAZY)
    @JsonManagedReference("student-user")
    private Student student;

    @JsonProperty("displayName")
    public String getDisplayName() {
        if (employee != null) {
            return employee.getEmployeeName();
        }
        if (student != null) {
            return student.getStudentName();
        }
        return username;
    }
}
