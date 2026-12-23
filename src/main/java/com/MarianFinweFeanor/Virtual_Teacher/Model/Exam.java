package com.MarianFinweFeanor.Virtual_Teacher.Model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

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

    @OneToMany(mappedBy = "exam", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("questionOrder")
    private List<ExamQuestion> questions = new ArrayList<>();

    public int getTotalPoints() {
        return questions.stream().mapToInt(ExamQuestion::getPoints).sum();
    }
}
