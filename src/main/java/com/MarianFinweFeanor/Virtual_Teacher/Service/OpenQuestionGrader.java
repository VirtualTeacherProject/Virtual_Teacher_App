package com.MarianFinweFeanor.Virtual_Teacher.Service;

import com.MarianFinweFeanor.Virtual_Teacher.Model.ExamAnswer;
import com.MarianFinweFeanor.Virtual_Teacher.Model.ExamQuestion;
import com.MarianFinweFeanor.Virtual_Teacher.Model.OpenQuestion;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.QuestionGrader;
import org.springframework.stereotype.Component;

import java.util.OptionalDouble;

/** SCRUM-18: leaves a written answer to the teacher; a missing one gets no points right away. */
@Component
public class OpenQuestionGrader implements QuestionGrader {

    @Override
    public boolean supports(ExamQuestion question) {
        return question instanceof OpenQuestion;
    }

    @Override
    public OptionalDouble grade(ExamQuestion question, ExamAnswer answer) {
        return answer.getText() == null ? OptionalDouble.of(0) : OptionalDouble.empty();
    }
}
