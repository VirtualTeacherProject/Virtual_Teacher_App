package com.MarianFinweFeanor.Virtual_Teacher.Service;

import com.MarianFinweFeanor.Virtual_Teacher.Model.*;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.CourseRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.EnrollmentRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.ExamAttemptRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.ExamRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseAccessService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.ExamService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.QuestionGrader;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * SCRUM-16. Depends only on repositories, graders and CourseAccessService, so
 * EnrollmentServiceImpl can use it without a dependency cycle.
 */
@Service
@Transactional
public class ExamServiceImpl implements ExamService {

    static final String BAD_MINIMUM = "The minimum grade must be between 1 and 100.";
    static final String BAD_WINDOW = "The end time must be after the start time.";
    static final String NOT_OPEN = "The exam has not started yet.";
    static final String CLOSED = "The exam is closed. Your answers were not saved.";
    static final String NO_QUESTIONS = "Add at least one question before requiring the exam.";
    static final String STILL_ACTIVE = "Stop requiring the exam before changing its questions.";
    static final String LOCKED = "Students have already taken this exam, so its questions can no longer change.";
    static final String BAD_ANSWER = "The answers do not match the exam. Please reload the page and try again.";
    static final String CANNOT_TAKE = "You cannot take this exam: you manage the course, are enrolled, have already passed "
            + "or wait for your last attempt to be graded.";
    static final String ALREADY_GRADED = "This attempt has already been graded.";
    static final String NOT_PASSED = "Pass the entrance exam before enrolling.";

    /** SCRUM-33: the exam page submits itself at the end; this is for the way to the server. */
    static final Duration GRACE = Duration.ofSeconds(30);

    private final ExamRepository examRepository;
    private final ExamAttemptRepository attemptRepository;
    private final CourseRepository courseRepository;
    private final UserRepository userRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final CourseAccessService courseAccessService;
    private final List<QuestionGrader> graders;

    @Autowired
    public ExamServiceImpl(ExamRepository examRepository,
                           ExamAttemptRepository attemptRepository,
                           CourseRepository courseRepository,
                           UserRepository userRepository,
                           EnrollmentRepository enrollmentRepository,
                           CourseAccessService courseAccessService,
                           List<QuestionGrader> graders) {
        this.examRepository = examRepository;
        this.attemptRepository = attemptRepository;
        this.courseRepository = courseRepository;
        this.userRepository = userRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.courseAccessService = courseAccessService;
        this.graders = graders;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Exam> getExam(Long courseId) {
        return examRepository.findByCourse_CourseId(courseId);
    }

    // --- managing --------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public Exam getManagedExam(Long courseId, String managerEmail) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new EntityNotFoundException("Course", courseId));
        courseAccessService.ensureCanManageCourse(course, managerEmail);   // SCRUM-52

        return examRepository.findByCourse_CourseId(courseId).orElseGet(() -> {
            Exam exam = new Exam();
            exam.setCourse(course);
            return exam;
        });
    }

    @Override
    public void saveSettings(Long courseId, String managerEmail, Double minimumGrade,
                             LocalDateTime opensAt, LocalDateTime closesAt, boolean active) {
        Exam exam = getManagedExam(courseId, managerEmail);
        // written this way round so that NaN is refused too
        if (minimumGrade == null || !(minimumGrade >= 1 && minimumGrade <= 100)) {
            throw new IllegalArgumentException(BAD_MINIMUM);
        }
        if (opensAt != null && closesAt != null && !closesAt.isAfter(opensAt)) {
            throw new IllegalArgumentException(BAD_WINDOW);
        }
        if (active && exam.getQuestions().isEmpty()) {
            throw new IllegalArgumentException(NO_QUESTIONS);
        }
        exam.setMinimumGrade(minimumGrade);
        exam.setOpensAt(opensAt);
        exam.setClosesAt(closesAt);
        exam.setActive(active);
        saveIfNew(exam);
    }

    @Override
    public void addQuestion(Long courseId, String managerEmail, QuestionType type, String text, Integer points,
                            List<String> options, List<Integer> correctOptions) {
        Exam exam = getManagedExam(courseId, managerEmail);
        ensureQuestionsCanChange(exam);

        ExamQuestion question = switch (type) {
            case MCQ -> new MultipleChoiceQuestion();
            case MSQ -> new MultipleSelectQuestion();
            case OEQ -> new OpenQuestion();
        };
        question.setText(required(text, "Question text", ExamQuestion.MAX_TEXT_LENGTH));
        if (points == null || points < 1 || points > ExamQuestion.MAX_POINTS) {
            throw new IllegalArgumentException("Points must be between 1 and " + ExamQuestion.MAX_POINTS + ".");
        }
        question.setPoints(points);
        if (question instanceof ChoiceQuestion choice) {
            addOptions(choice, options, correctOptions == null ? Set.of() : new HashSet<>(correctOptions));
        }

        question.setExam(exam);
        question.setQuestionOrder(exam.getQuestions().stream()
                .mapToInt(ExamQuestion::getQuestionOrder).max().orElse(0) + 1);
        exam.getQuestions().add(question);
        saveIfNew(exam);
    }

    @Override
    public void deleteQuestion(Long courseId, Long questionId, String managerEmail) {
        Exam exam = getManagedExam(courseId, managerEmail);
        ensureQuestionsCanChange(exam);
        if (!exam.getQuestions().removeIf(q -> questionId.equals(q.getQuestionId()))) {
            throw new EntityNotFoundException("Question", questionId);
        }
        saveIfNew(exam);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasAttempts(Long courseId) {
        return attemptRepository.existsByExam_Course_CourseId(courseId);
    }

    /** A loaded exam is written by dirty checking; merging it could insert a new question twice. */
    private void saveIfNew(Exam exam) {
        if (exam.getExamId() == null) {
            examRepository.save(exam);
        }
    }

    private void ensureQuestionsCanChange(Exam exam) {
        if (hasAttempts(exam.getCourse().getCourseId())) {
            throw new IllegalArgumentException(LOCKED);
        }
        // otherwise the questions could change under a student who is answering them
        if (exam.isActive()) {
            throw new IllegalArgumentException(STILL_ACTIVE);
        }
    }

    private static void addOptions(ChoiceQuestion question, List<String> options, Set<Integer> correct) {
        for (int i = 0; options != null && i < options.size(); i++) {
            String option = options.get(i);
            if (option == null || option.isBlank()) {
                continue;
            }
            question.addOption(required(option, "An option", QuestionOption.MAX_TEXT_LENGTH), correct.contains(i));
        }
        int count = question.getOptions().size();
        if (count < ChoiceQuestion.MIN_OPTIONS || count > ChoiceQuestion.MAX_OPTIONS) {
            throw new IllegalArgumentException("A question needs " + ChoiceQuestion.MIN_OPTIONS + " to "
                    + ChoiceQuestion.MAX_OPTIONS + " options.");
        }
        if (question.getOptions().stream().map(o -> o.getText().toLowerCase()).distinct().count() < count) {
            throw new IllegalArgumentException("Two options are the same.");
        }
        long marked = question.getOptions().stream().filter(QuestionOption::isCorrect).count();
        // fewer than sent: an empty option was marked as correct
        if (marked == 0 || marked < correct.size()) {
            throw new IllegalArgumentException("Mark only filled-in options as correct, and at least one.");
        }
        if (question.getType() == QuestionType.MCQ && marked > 1) {
            throw new IllegalArgumentException("A multiple-choice question has exactly one correct option. "
                    + "Use multiple select for more.");
        }
    }

    private static String required(String value, String name, int maxLength) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty() || trimmed.length() > maxLength) {
            throw new IllegalArgumentException(name + " must have 1 to " + maxLength + " characters.");
        }
        return trimmed;
    }

    // --- grading open answers (SCRUM-18) -------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public List<ExamAttempt> getAttemptsToGrade(Long courseId, String managerEmail) {
        getManagedExam(courseId, managerEmail);
        return attemptRepository.findByExam_Course_CourseIdAndScoreIsNullOrderBySubmittedAtAsc(courseId);
    }

    @Override
    @Transactional(readOnly = true)
    public long countAttemptsToGrade(Long courseId) {
        return attemptRepository.countByExam_Course_CourseIdAndScoreIsNull(courseId);
    }

    @Override
    public ExamAttempt gradeAttempt(Long courseId, Long attemptId, String managerEmail, Map<Long, Double> points) {
        getManagedExam(courseId, managerEmail);
        ExamAttempt attempt = attemptRepository.findById(attemptId)
                .filter(a -> courseId.equals(a.getExam().getCourse().getCourseId()))
                .orElseThrow(() -> new EntityNotFoundException("Exam attempt", attemptId));
        // final: the student may have enrolled or taken the exam again since
        if (!attempt.isWaitingForGrading()) {
            throw new IllegalArgumentException(ALREADY_GRADED);
        }

        List<ExamAnswer> waiting = attempt.getAnswers().stream().filter(a -> a.getPoints() == null).toList();
        // all are checked before any is changed, so a refused form changes nothing
        for (ExamAnswer answer : waiting) {
            Double given = points.get(answer.getAnswerId());
            int max = answer.getQuestion().getPoints();
            if (given == null || !(given >= 0 && given <= max)) {
                throw new IllegalArgumentException("Give every answer points between 0 and its maximum.");
            }
        }
        waiting.forEach(answer -> answer.setPoints(points.get(answer.getAnswerId())));
        settle(attempt);
        return attempt;
    }

    // --- taking ------------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public Exam getActiveExam(Long courseId) {
        return examRepository.findByCourse_CourseId(courseId)
                .filter(Exam::isActive)
                .filter(exam -> "PUBLISHED".equals(exam.getCourse().getStatus()))
                .orElseThrow(() -> new EntityNotFoundException("Entrance exam of course", courseId));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean canTakeExam(Long courseId, String userEmail) {
        Exam exam = getActiveExam(courseId);
        return exam.getWindow() == ExamWindow.OPEN && isEligible(exam, userEmail);
    }

    /** Whether the user may take the exam at all, whatever the time is. */
    private boolean isEligible(Exam exam, String userEmail) {
        Long courseId = exam.getCourse().getCourseId();
        return !courseAccessService.canManageCourse(exam.getCourse(), userEmail)
                && !enrollmentRepository.existsByStudent_EmailAndCourse_CourseId(userEmail, courseId)
                && !hasPassed(courseId, userEmail)
                && !isWaitingForGrading(courseId, userEmail);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isWaitingForGrading(Long courseId, String userEmail) {
        return attemptRepository.existsByExam_Course_CourseIdAndStudent_EmailAndScoreIsNull(courseId, userEmail);
    }

    @Override
    public ExamAttempt submit(Long courseId, String userEmail, Map<Long, List<String>> answers) {
        Exam exam = getActiveExam(courseId);
        ExamWindow window = exam.getWindow();   // SCRUM-17
        if (window == ExamWindow.UPCOMING) {
            throw new IllegalStateException(NOT_OPEN);
        }
        if (window == ExamWindow.CLOSED && !LocalDateTime.now().isBefore(exam.getClosesAt().plus(GRACE))) {
            throw new IllegalStateException(CLOSED);
        }
        if (!isEligible(exam, userEmail)) {
            throw new IllegalStateException(CANNOT_TAKE);
        }
        User student = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new EntityNotFoundException("User", userEmail));

        Set<Long> questionIds = exam.getQuestions().stream()
                .map(ExamQuestion::getQuestionId).collect(Collectors.toSet());
        if (!questionIds.containsAll(answers.keySet())) {
            throw new IllegalArgumentException(BAD_ANSWER);
        }

        ExamAttempt attempt = new ExamAttempt();
        attempt.setExam(exam);
        attempt.setStudent(student);
        attempt.setSubmittedAt(LocalDateTime.now());
        attempt.setMinimumGrade(exam.getMinimumGrade());

        for (ExamQuestion question : exam.getQuestions()) {
            ExamAnswer answer = new ExamAnswer();
            answer.setAttempt(attempt);
            answer.setQuestion(question);
            fillIn(answer, question, answers.getOrDefault(question.getQuestionId(), List.of()));
            OptionalDouble points = graderFor(question).grade(question, answer);
            answer.setPoints(points.isPresent() ? points.getAsDouble() : null);
            attempt.getAnswers().add(answer);
        }

        settle(attempt);
        return attemptRepository.save(attempt);
    }

    /** Sets the score and the result once every answer has points. */
    private static void settle(ExamAttempt attempt) {
        if (attempt.getAnswers().stream().map(ExamAnswer::getPoints).anyMatch(Objects::isNull)) {
            return;
        }
        double earned = attempt.getAnswers().stream().mapToDouble(ExamAnswer::getPoints).sum();
        // rounded first, so the score a student sees is the one that is compared
        double score = Math.round(earned / attempt.getExam().getTotalPoints() * 10000) / 100.0;
        attempt.setScore(score);
        attempt.setPassed(score >= attempt.getMinimumGrade());
    }

    private static void fillIn(ExamAnswer answer, ExamQuestion question, List<String> values) {
        if (question instanceof ChoiceQuestion choice) {
            for (String value : values) {
                // only this question's own options, never an id from another question
                answer.getSelectedOptions().add(choice.getOptions().stream()
                        .filter(o -> o.getOptionId().toString().equals(value))
                        .findFirst()
                        .orElseThrow(() -> new IllegalArgumentException(BAD_ANSWER)));
            }
            return;
        }
        if (values.size() > 1) {
            throw new IllegalArgumentException(BAD_ANSWER);
        }
        // browsers send line breaks as two characters but count them as one
        String text = values.isEmpty() ? "" : values.get(0).replace("\r\n", "\n").trim();
        if (text.length() > ExamAnswer.MAX_TEXT_LENGTH) {
            throw new IllegalArgumentException(
                    "An answer can have at most " + ExamAnswer.MAX_TEXT_LENGTH + " characters.");
        }
        answer.setText(text.isEmpty() ? null : text);
    }

    private QuestionGrader graderFor(ExamQuestion question) {
        return graders.stream()
                .filter(g -> g.supports(question))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No grader for question type " + question.getType()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExamAttempt> getOwnAttempts(Long courseId, String userEmail) {
        return attemptRepository.findByExam_Course_CourseIdAndStudent_EmailOrderBySubmittedAtDesc(courseId, userEmail);
    }

    // --- enrolment -----------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public boolean isBlockedByExam(Long courseId, String userEmail) {
        return examRepository.existsByCourse_CourseIdAndActiveTrue(courseId)
                && (userEmail == null || !hasPassed(courseId, userEmail));
    }

    @Override
    @Transactional(readOnly = true)
    public void ensureExamPassed(String userEmail, Long courseId) {
        if (isBlockedByExam(courseId, userEmail)) {
            throw new IllegalStateException(NOT_PASSED);
        }
    }

    private boolean hasPassed(Long courseId, String userEmail) {
        return attemptRepository.existsByExam_Course_CourseIdAndStudent_EmailAndPassedTrue(courseId, userEmail);
    }
}
