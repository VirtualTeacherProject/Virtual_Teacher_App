package com.MarianFinweFeanor.Virtual_Teacher.Model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * SCRUM-16: a question of an entrance exam. Each type is a subclass in the same
 * table and has its own QuestionGrader; a new type needs both.
 */
@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "exam_questions")
@Inheritance(strategy = InheritanceType.SINGLE_TABLE)
@DiscriminatorColumn(name = "question_type", length = 20)
public abstract class ExamQuestion {

    public static final int MAX_TEXT_LENGTH = 1000;
    public static final int MAX_POINTS = 100;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "question_id")
    private Long questionId;

    @ManyToOne
    @JoinColumn(name = "exam_id", nullable = false)
    private Exam exam;

    @Column(name = "question_text", nullable = false, length = MAX_TEXT_LENGTH)
    private String text;

    @Column(name = "points", nullable = false)
    private int points = 1;

    @Column(name = "question_order", nullable = false)
    private int questionOrder;

    public abstract QuestionType getType();
}
