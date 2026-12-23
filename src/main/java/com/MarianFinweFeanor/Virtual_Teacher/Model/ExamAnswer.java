package com.MarianFinweFeanor.Virtual_Teacher.Model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.LinkedHashSet;
import java.util.Set;

/** SCRUM-16: a student's answer to one question; no selected option and no text means unanswered. */
@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "exam_answers")
public class ExamAnswer {

    public static final int MAX_TEXT_LENGTH = 5000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "answer_id")
    private Long answerId;

    @ManyToOne
    @JoinColumn(name = "attempt_id", nullable = false)
    private ExamAttempt attempt;

    @ManyToOne
    @JoinColumn(name = "question_id", nullable = false)
    private ExamQuestion question;

    @ManyToMany
    @JoinTable(name = "exam_answer_options",
            joinColumns = @JoinColumn(name = "answer_id"),
            inverseJoinColumns = @JoinColumn(name = "option_id"))
    private Set<QuestionOption> selectedOptions = new LinkedHashSet<>();

    /** SCRUM-18: the answer to an open question. */
    @Column(name = "answer_text", length = MAX_TEXT_LENGTH)
    private String text;

    /** Points the grader or the teacher gave; null while it waits for the teacher (SCRUM-18). */
    @Column(name = "points")
    private Double points;
}
