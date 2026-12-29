package com.MarianFinweFeanor.Virtual_Teacher.Model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Data
@NoArgsConstructor
@Entity
@Table(name = "users")
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "user_id")
    private Long userId;

    @NotBlank
    @Email
    @Size(max = 254) // typical upper bound for email
    @Column(name = "email", nullable = false, length = 254, unique = true)
    private String email;

    @NotBlank
    @ToString.Exclude         // prevents printing password in logs via Lombok @Data
    @JsonIgnore               // prevents exposing in JSON responses (e.g., REST)
    @Column(name = "password", nullable = false, length = 100)
    private String password;

    @NotBlank
    @Size(max = 50)
    @Column(name = "first_name", nullable = false, length = 50)
    private String firstName;

    @NotBlank
    @Size(max = 50)
    @Column(name = "last_name", nullable = false, length = 50)
    private String lastName;

    // URLs are longer than 40; make it 255 (or TEXT if you prefer)
    @Size(max = 255)
    @Column(name = "profile_picture", length = 255)
    private String profilePicture;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 20)
    private UserRole role;

    // imports: jakarta.validation.constraints.Pattern, NotBlank, Size
    @NotBlank
    @Size(max = 20)
    @Pattern(regexp = "ACTIVE|PASSIVE", message = "Status must be ACTIVE or PASSIVE")
    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(nullable = false)
    private boolean teacherApproved = false;

    /**
     * SCRUM-43: false until the user opens the link sent to their address.
     * Unverified users can log in and browse but cannot change anything.
     * Read-only in JSON so a client cannot verify itself.
     */
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified = false;

    /** SCRUM-32: whether the teacher's profile page shows their tutoring times. */
    @JsonIgnore
    @Column(name = "tutoring_enabled", nullable = false)
    private boolean tutoringEnabled = false;


    // --- Enrollments owned by this student ---
    @OneToMany(mappedBy = "student", cascade = CascadeType.ALL,
            orphanRemoval = true, fetch = FetchType.LAZY)
    @JsonIgnore
    private Set<Enrollment> enrollments = new HashSet<>();

    // ---------- Helpers ----------
    /** Convenience: the set of Courses the user is enrolled in. */
    // Audit issue 17: not in JSON; it looped through Course.getStudents()
    @JsonIgnore
    public Set<Course> getCourses() {
        return enrollments.stream()
                .map(Enrollment::getCourse)   // requires Enrollment#getCourse()
                .collect(java.util.stream.Collectors.toSet());
    }

    /** SCRUM-32: only active, approved teachers have a page at /teachers/{id}. */
    public boolean hasTeacherProfile() {
        return role == UserRole.TEACHER && teacherApproved && "ACTIVE".equalsIgnoreCase(status);
    }

    public Long getUserId() {
        return userId;
    }

    public String getEmail() {
        return email;
    }

    public String getFirstName(){
        return firstName;
    }

    public String getLastName(){
        return lastName;
    }

    public boolean isTeacherApproved()
    {
        return teacherApproved;
    }

    public void setTeacherApproved(boolean teacherApproved)
    {
        this.teacherApproved = teacherApproved;
    }



    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof User)) return false;
        User other = (User) o;   // cast to User
        return userId != null && userId.equals(other.getUserId());
    }

    @Override
    public int hashCode() {
        return (userId != null ? userId.hashCode() : 0);
    }


}
