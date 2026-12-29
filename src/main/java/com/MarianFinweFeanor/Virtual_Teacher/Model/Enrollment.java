package com.MarianFinweFeanor.Virtual_Teacher.Model;


import jakarta.persistence.*;
import org.springframework.cglib.core.Local;

import java.time.LocalDateTime;

@Entity
@Table(name = "enrollments",
        uniqueConstraints = @UniqueConstraint(
                name = Enrollment.UNIQUE_STUDENT_COURSE,
                columnNames = {"student_id", "course_id"}))
public class Enrollment {

    /** Audit issue 22: a student is enrolled in a course at most once. */
    public static final String UNIQUE_STUDENT_COURSE = "uk_enrollments_student_course";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column (name = "enrollment_id")
    private Long enrollmentId;

    @ManyToOne(optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @ManyToOne(optional = false)
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @Column(name = "average_grade", length = 10)
    private Double averageGrade;

    @Enumerated(EnumType.STRING)
    @Column(name = "completion_status", length = 30, nullable = false)
    private CompletionStatus completionStatus = CompletionStatus.IN_PROGRESS;

    @Column(name = "enrolled_at", nullable = false)
    private LocalDateTime enrolledAt = LocalDateTime.now();

    @Column(name = "rating")
    private Integer rating;  // 1..5

    @Column(name = "review_text", length = 1000)
    private String reviewText;

    @Column(name = "rated_at")
    private LocalDateTime ratedAt;

    // SCRUM-47: when the course was completed; the date on the certificate
    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    // SCRUM-30: the student's group in this course; null when they have none
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "group_id")
    private CourseGroup courseGroup;

    /** SCRUM-37: the student may edit this course's lectures and resources (CourseAccessService.canEditCourseContent). */
    @Column(name = "assistant", nullable = false)
    private boolean assistant = false;

    public boolean isAssistant() { return assistant; }
    public void setAssistant(boolean assistant) { this.assistant = assistant; }

    public CourseGroup getCourseGroup() { return courseGroup; }
    public void setCourseGroup(CourseGroup courseGroup) { this.courseGroup = courseGroup; }

    public LocalDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(LocalDateTime completedAt) { this.completedAt = completedAt; }

    // --- getters/setters (write them or use Lombok @Getter/@Setter) ---
    public Long getEnrollmentId() { return enrollmentId; }
    public void setEnrollmentId(Long enrollmentId) {
        this.enrollmentId = enrollmentId;
    }
    public User getStudent() { return student; }
    public void setStudent(User student) {
        this.student = student;
    }
    public Course getCourse() { return course; }
    public void setCourse(Course course) {
        this.course = course; }

    public enum CompletionStatus { IN_PROGRESS, COMPLETED, DROPPED }

    public CompletionStatus getCompletionStatus() { return completionStatus; }

    public void setCompletionStatus(CompletionStatus completionStatus) {
        this.completionStatus = completionStatus;
    }

    public Double getAverageGrade() { return averageGrade;}

    public void setAverageGrade(Double averageGrade) {
        this.averageGrade = averageGrade;
    }

    public LocalDateTime getEnrolledAt() {return enrolledAt;}
    public void setEnrolledAt (LocalDateTime enrolledAt) {
        this.enrolledAt = enrolledAt;
    }

    public Integer getRating() { return rating; }

    public void setRating(Integer rating){ this.rating = rating; }

    public String getReviewText(){return reviewText;}

    public void setReviewText(String reviewText){this.reviewText = reviewText;}

    public LocalDateTime getRatedAt(){return ratedAt;}

    public void setRatedAt(LocalDateTime ratedAt){this.ratedAt = ratedAt;}

    // equals/hashCode: ONLY on enrollmentId (or on student+course if you don’t use generated id),
    // and NEVER include collections to avoid recursion/StackOverflow.

    public void setAverageGradeForCourse () {

    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Enrollment)) return false;
        Enrollment other = (Enrollment) o;
        return enrollmentId != null && enrollmentId.equals(other.enrollmentId);
    }

    @Override
    public int hashCode() {
        return (enrollmentId != null ? enrollmentId.hashCode() : 0);
    }

}
