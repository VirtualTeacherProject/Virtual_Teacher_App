package com.MarianFinweFeanor.Virtual_Teacher.Model;

import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;

/** SCRUM-18: one or more options are correct; only exactly the right selection counts. */
@Entity
@DiscriminatorValue("MSQ")
public class MultipleSelectQuestion extends ChoiceQuestion {

    @Override
    public QuestionType getType() {
        return QuestionType.MSQ;
    }
}
