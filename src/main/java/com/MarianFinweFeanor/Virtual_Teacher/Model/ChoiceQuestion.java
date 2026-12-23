package com.MarianFinweFeanor.Virtual_Teacher.Model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/** SCRUM-16: a question answered by choosing among options. */
@Entity
@Getter
@Setter
@NoArgsConstructor
public abstract class ChoiceQuestion extends ExamQuestion {

    public static final int MIN_OPTIONS = 2;
    public static final int MAX_OPTIONS = 6;

    @OneToMany(mappedBy = "question", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("optionOrder")
    private List<QuestionOption> options = new ArrayList<>();

    public void addOption(String text, boolean correct) {
        QuestionOption option = new QuestionOption();
        option.setQuestion(this);
        option.setText(text);
        option.setCorrect(correct);
        option.setOptionOrder(options.size() + 1);
        options.add(option);
    }
}
