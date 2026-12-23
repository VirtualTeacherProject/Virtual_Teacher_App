package com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Exam;
import com.MarianFinweFeanor.Virtual_Teacher.Model.ExamAttempt;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** SCRUM-16: a course's entrance exam. */
public interface ExamService {

    /** The course's exam, active or not. */
    Optional<Exam> getExam(Long courseId);

    // --- the course's own teacher or an admin ---

    /** The exam to manage; an unsaved one with the defaults when the course has none yet. */
    Exam getManagedExam(Long courseId, String managerEmail);

    /** Sets the minimum grade and whether the exam is required; creates the exam on first use. */
    void saveSettings(Long courseId, String managerEmail, Double minimumGrade, boolean active);

    /** Blank options are ignored; correctOption is an index into the given list. */
    void addMultipleChoiceQuestion(Long courseId, String managerEmail, String text, Integer points,
                                   List<String> options, Integer correctOption);

    void deleteQuestion(Long courseId, Long questionId, String managerEmail);

    /** True once anybody has taken the exam: its questions can no longer change. */
    boolean hasAttempts(Long courseId);

    // --- students ---

    /** The active exam of a published course; not found otherwise. */
    Exam getActiveExam(Long courseId);

    /** False for managers, enrolled students and students who have already passed. */
    boolean canTakeExam(Long courseId, String userEmail);

    /** Grades and stores an attempt. answers: question id to the chosen option ids. */
    ExamAttempt submit(Long courseId, String userEmail, Map<Long, List<Long>> answers);

    /** The user's own attempts, newest first. */
    List<ExamAttempt> getOwnAttempts(Long courseId, String userEmail);

    /** True when the course has an active exam the user (null: a visitor) has not passed. */
    boolean isBlockedByExam(Long courseId, String userEmail);

    /** Throws IllegalStateException when the exam still has to be passed before enrolling. */
    void ensureExamPassed(String userEmail, Long courseId);
}
