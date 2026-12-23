package com.MarianFinweFeanor.Virtual_Teacher.Service;

import com.MarianFinweFeanor.Virtual_Teacher.Model.ChoiceQuestion;
import com.MarianFinweFeanor.Virtual_Teacher.Model.ExamAnswer;
import com.MarianFinweFeanor.Virtual_Teacher.Model.ExamQuestion;
import com.MarianFinweFeanor.Virtual_Teacher.Model.QuestionOption;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.QuestionGrader;
import org.springframework.stereotype.Component;

import java.util.OptionalDouble;

/**
 * SCRUM-16, SCRUM-18: multiple choice and multiple select. All or nothing: full
 * points for exactly the correct options, otherwise none.
 */
@Component
public class ChoiceGrader implements QuestionGrader {

    @Override
    public boolean supports(ExamQuestion question) {
        return question instanceof ChoiceQuestion;
    }

    @Override
    public OptionalDouble grade(ExamQuestion question, ExamAnswer answer) {
        long correct = ((ChoiceQuestion) question).getOptions().stream().filter(QuestionOption::isCorrect).count();
        boolean right = answer.getSelectedOptions().size() == correct
                && answer.getSelectedOptions().stream().allMatch(QuestionOption::isCorrect);
        return OptionalDouble.of(right ? question.getPoints() : 0);
    }
}
