package com.MarianFinweFeanor.Virtual_Teacher.Model;

import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;

/** SCRUM-18: answered with text and graded by a teacher. */
@Entity
@DiscriminatorValue("OEQ")
public class OpenQuestion extends ExamQuestion {

    @Override
    public QuestionType getType() {
        return QuestionType.OEQ;
    }
}
