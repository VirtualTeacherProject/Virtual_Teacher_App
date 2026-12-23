package com.MarianFinweFeanor.Virtual_Teacher.Model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** SCRUM-16: one submitted entrance exam. Failed attempts are kept; one passed attempt allows enrolling. */
@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "exam_attempts")
public class ExamAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "attempt_id")
    private Long attemptId;

    @ManyToOne
    @JoinColumn(name = "exam_id", nullable = false)
    private Exam exam;

    @ManyToOne
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @Column(name = "submitted_at", nullable = false)
    private LocalDateTime submittedAt;

    /** Percentage of the exam's points, rounded to two decimals; null while it waits for grading (SCRUM-18). */
    @Column(name = "score")
    private Double score;

    /** The exam's minimum grade at submission: a later change does not touch this attempt. */
    @Column(name = "minimum_grade", nullable = false)
    private double minimumGrade;

    /** False while the attempt waits for grading. */
    @Column(name = "passed", nullable = false)
    private boolean passed;

    @OneToMany(mappedBy = "attempt", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ExamAnswer> answers = new ArrayList<>();

    /** SCRUM-18: a teacher still has to grade an open answer. */
    public boolean isWaitingForGrading() {
        return score == null;
    }
}
