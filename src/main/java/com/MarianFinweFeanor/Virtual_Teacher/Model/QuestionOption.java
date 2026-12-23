package com.MarianFinweFeanor.Virtual_Teacher.Model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** SCRUM-16: an option of a choice question. Never show "correct" to students. */
@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "exam_question_options")
public class QuestionOption {

    public static final int MAX_TEXT_LENGTH = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "option_id")
    private Long optionId;

    @ManyToOne
    @JoinColumn(name = "question_id", nullable = false)
    private ChoiceQuestion question;

    @Column(name = "option_text", nullable = false, length = MAX_TEXT_LENGTH)
    private String text;

    @Column(name = "correct", nullable = false)
    private boolean correct;

    @Column(name = "option_order", nullable = false)
    private int optionOrder;
}
