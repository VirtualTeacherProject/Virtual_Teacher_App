package com.MarianFinweFeanor.Virtual_Teacher.Model;

/** SCRUM-16, SCRUM-18: the kinds of exam question. The names are also the values of exam_questions.question_type. */
public enum QuestionType {
    MCQ("Multiple choice: one correct option"),
    MSQ("Multiple select: one or more correct options"),
    OEQ("Open question: graded by the teacher");

    private final String label;

    QuestionType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
