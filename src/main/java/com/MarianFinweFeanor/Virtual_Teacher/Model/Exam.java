package com.MarianFinweFeanor.Virtual_Teacher.Model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * SCRUM-16: the entrance exam of a course. It blocks enrolment only while it is
 * active, so a teacher can write the questions first and switch it on later.
 */
@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "exams")
public class Exam {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "exam_id")
    private Long examId;

    @OneToOne
    @JoinColumn(name = "course_id", nullable = false, unique = true)
    private Course course;

    /** Percentage (1-100) a student needs in one attempt. */
    @Column(name = "minimum_grade", nullable = false)
    private double minimumGrade = 50.0;

    @Column(name = "active", nullable = false)
    private boolean active = false;

    /** SCRUM-17: the exam can be taken from here on; null: from the start. */
    @Column(name = "opens_at")
    private LocalDateTime opensAt;

    /** SCRUM-17: the exam can be taken until just before this moment; null: no end. */
    @Column(name = "closes_at")
    private LocalDateTime closesAt;

    @OneToMany(mappedBy = "exam", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("questionOrder")
    private List<ExamQuestion> questions = new ArrayList<>();

    /** SCRUM-17: in the server's time, like every other date in the app. */
    public ExamWindow getWindow() {
        LocalDateTime now = LocalDateTime.now();
        if (opensAt != null && now.isBefore(opensAt)) {
            return ExamWindow.UPCOMING;
        }
        return closesAt != null && !now.isBefore(closesAt) ? ExamWindow.CLOSED : ExamWindow.OPEN;
    }

    /**
     * SCRUM-33: seconds until the end, 0 after it and null without an end. Rounded up,
     * so a page that waits this long never finds the exam still open.
     */
    public Long getSecondsLeft() {
        if (closesAt == null) {
            return null;
        }
        long millis = Duration.between(LocalDateTime.now(), closesAt).toMillis();
        return Math.max(0, (millis + 999) / 1000);
    }

    public int getTotalPoints() {
        return questions.stream().mapToInt(ExamQuestion::getPoints).sum();
    }
}
