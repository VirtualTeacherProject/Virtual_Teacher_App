package com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Exam;
import com.MarianFinweFeanor.Virtual_Teacher.Model.ExamAttempt;
import com.MarianFinweFeanor.Virtual_Teacher.Model.QuestionType;

import java.time.LocalDateTime;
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

    /**
     * Sets the minimum grade, the start and end time (SCRUM-17; null: no limit) and
     * whether the exam is required; creates the exam on first use.
     */
    void saveSettings(Long courseId, String managerEmail, Double minimumGrade,
                      LocalDateTime opensAt, LocalDateTime closesAt, boolean active);

    /**
     * Blank options are ignored; correctOptions are indexes into the given list.
     * An open question (SCRUM-18) ignores both.
     */
    void addQuestion(Long courseId, String managerEmail, QuestionType type, String text, Integer points,
                     List<String> options, List<Integer> correctOptions);

    void deleteQuestion(Long courseId, Long questionId, String managerEmail);

    /** True once anybody has taken the exam: its questions can no longer change. */
    boolean hasAttempts(Long courseId);

    /** SCRUM-18: attempts with an open answer that is not graded yet, oldest first. */
    List<ExamAttempt> getAttemptsToGrade(Long courseId, String managerEmail);

    long countAttemptsToGrade(Long courseId);

    /** SCRUM-18: points per answer id, for every answer that waits; settles the score and the result. */
    ExamAttempt gradeAttempt(Long courseId, Long attemptId, String managerEmail, Map<Long, Double> points);

    // --- students ---

    /** The active exam of a published course; not found otherwise. */
    Exam getActiveExam(Long courseId);

    /**
     * False outside the exam's start and end time (SCRUM-17), for managers, enrolled
     * students, students who have already passed and students whose last attempt
     * still waits for grading.
     */
    boolean canTakeExam(Long courseId, String userEmail);

    /** SCRUM-18: the user has an attempt a teacher still has to grade. */
    boolean isWaitingForGrading(Long courseId, String userEmail);

    /**
     * Grades and stores an attempt; without a score when a teacher has to grade it.
     * answers: question id to the chosen option ids, or to the text of an open answer.
     */
    ExamAttempt submit(Long courseId, String userEmail, Map<Long, List<String>> answers);

    /** The user's own attempts, newest first. */
    List<ExamAttempt> getOwnAttempts(Long courseId, String userEmail);

    /** True when the course has an active exam the user (null: a visitor) has not passed. */
    boolean isBlockedByExam(Long courseId, String userEmail);

    /** Throws IllegalStateException when the exam still has to be passed before enrolling. */
    void ensureExamPassed(String userEmail, Long courseId);
}
