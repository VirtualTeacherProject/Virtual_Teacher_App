package com.MarianFinweFeanor.Virtual_Teacher.Service;

import com.MarianFinweFeanor.Virtual_Teacher.Model.ExamAnswer;
import com.MarianFinweFeanor.Virtual_Teacher.Model.ExamQuestion;
import com.MarianFinweFeanor.Virtual_Teacher.Model.MultipleChoiceQuestion;
import com.MarianFinweFeanor.Virtual_Teacher.Model.QuestionOption;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.QuestionGrader;
import org.springframework.stereotype.Component;

/** SCRUM-16: full points for exactly the one correct option, otherwise none. */
@Component
public class MultipleChoiceGrader implements QuestionGrader {

    @Override
    public boolean supports(ExamQuestion question) {
        return question instanceof MultipleChoiceQuestion;
    }

    @Override
    public double grade(ExamQuestion question, ExamAnswer answer) {
        boolean right = answer.getSelectedOptions().size() == 1
                && answer.getSelectedOptions().stream().allMatch(QuestionOption::isCorrect);
        return right ? question.getPoints() : 0;
    }
}
