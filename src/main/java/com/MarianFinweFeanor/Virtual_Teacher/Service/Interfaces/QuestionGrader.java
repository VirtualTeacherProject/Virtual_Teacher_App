package com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces;

import com.MarianFinweFeanor.Virtual_Teacher.Model.ExamAnswer;
import com.MarianFinweFeanor.Virtual_Teacher.Model.ExamQuestion;

/** SCRUM-16: grades the answers of one question type. Implementations are Spring beans; ExamServiceImpl picks one. */
public interface QuestionGrader {

    boolean supports(ExamQuestion question);

    /** Points for the answer, from 0 to the question's points. */
    double grade(ExamQuestion question, ExamAnswer answer);
}
