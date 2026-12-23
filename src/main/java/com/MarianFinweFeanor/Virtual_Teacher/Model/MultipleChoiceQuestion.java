package com.MarianFinweFeanor.Virtual_Teacher.Model;

import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;

/** SCRUM-16: exactly one option is correct. */
@Entity
@DiscriminatorValue("MCQ")
public class MultipleChoiceQuestion extends ChoiceQuestion {

    @Override
    public QuestionType getType() {
        return QuestionType.MCQ;
    }
}
