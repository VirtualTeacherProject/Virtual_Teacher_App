package com.MarianFinweFeanor.Virtual_Teacher.Service;

import com.MarianFinweFeanor.Virtual_Teacher.Model.*;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.*;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseAccessService;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** SCRUM-16 */
@ExtendWith(MockitoExtension.class)
class ExamServiceImplTest {

    private static final String TEACHER = "tina@test.com";
    private static final String STUDENT = "anna@test.com";

    @Mock private ExamRepository examRepository;
    @Mock private ExamAttemptRepository attemptRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private UserRepository userRepository;
    @Mock private EnrollmentRepository enrollmentRepository;
    @Mock private CourseAccessService courseAccessService;

    private ExamServiceImpl service;
    private Course course;
    private Exam exam;

    @BeforeEach
    void setUp() {
        service = serviceWith(List.of(new ChoiceGrader(), new OpenQuestionGrader()));
        course = new Course();
        course.setCourseId(10L);
        course.setStatus("PUBLISHED");
        exam = new Exam();
        exam.setExamId(1L);
        exam.setCourse(course);
        lenient().when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        lenient().when(examRepository.findByCourse_CourseId(10L)).thenReturn(Optional.of(exam));
        lenient().when(attemptRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        lenient().when(userRepository.findByEmail(STUDENT)).thenReturn(Optional.of(new User()));
    }

    private ExamServiceImpl serviceWith(List<com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.QuestionGrader> graders) {
        return new ExamServiceImpl(examRepository, attemptRepository, courseRepository, userRepository,
                enrollmentRepository, courseAccessService, graders);
    }

    /** Option ids are id*10+1 (correct) and id*10+2 (wrong). */
    private void question(long id, int points) {
        MultipleChoiceQuestion question = new MultipleChoiceQuestion();
        question.setQuestionId(id);
        question.setPoints(points);
        question.setQuestionOrder((int) id);
        question.addOption("right", true);
        question.addOption("wrong", false);
        question.getOptions().get(0).setOptionId(id * 10 + 1);
        question.getOptions().get(1).setOptionId(id * 10 + 2);
        exam.getQuestions().add(question);
    }

    private void add(String text, Integer points, List<String> options, Integer correct) {
        service.addQuestion(10L, TEACHER, QuestionType.MCQ, text, points, options,
                correct == null ? null : List.of(correct));
    }

    // --- managing ----------------------------------------------------------------

    @Test
    void managing_shouldBeRefused_forAnotherTeacher() {
        doThrow(new AccessDeniedException("no")).when(courseAccessService).ensureCanManageCourse(course, TEACHER);

        assertThatThrownBy(() -> service.getManagedExam(10L, TEACHER)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.saveSettings(10L, TEACHER, 50.0, null, null, false)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> add("Q", 1, List.of("a", "b"), 0)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.deleteQuestion(10L, 1L, TEACHER)).isInstanceOf(AccessDeniedException.class);
        assertThat(exam.getQuestions()).isEmpty();
    }

    @Test
    void managing_shouldAnswerNotFound_forMissingCourse() {
        assertThatThrownBy(() -> service.getManagedExam(99L, TEACHER)).isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void saveSettings_shouldCreateTheExam_onFirstUse() {
        when(examRepository.findByCourse_CourseId(10L)).thenReturn(Optional.empty());

        service.saveSettings(10L, TEACHER, 70.0, null, null, false);

        verify(examRepository).save(argThat(e -> e.getCourse() == course && e.getMinimumGrade() == 70.0 && !e.isActive()));
    }

    @Test
    void saveSettings_shouldRefuseABadMinimumGrade() {
        for (Double bad : Arrays.asList(null, 0.0, 100.5, Double.NaN)) {
            assertThatThrownBy(() -> service.saveSettings(10L, TEACHER, bad, null, null, false))
                    .hasMessage(ExamServiceImpl.BAD_MINIMUM);
        }
    }

    @Test
    void saveSettings_shouldActivateOnlyAnExamWithQuestions() {
        assertThatThrownBy(() -> service.saveSettings(10L, TEACHER, 50.0, null, null, true))
                .hasMessage(ExamServiceImpl.NO_QUESTIONS);
        assertThat(exam.isActive()).isFalse();

        question(1, 1);
        service.saveSettings(10L, TEACHER, 50.0, null, null, true);
        assertThat(exam.isActive()).isTrue();
    }

    @Test
    void addQuestion_shouldSkipBlankOptions_andKeepTheRightOneCorrect() {
        question(4, 1);

        add("  1 + 1? ", 2, Arrays.asList("", "3", null, " 2 "), 3);

        ChoiceQuestion added = (ChoiceQuestion) exam.getQuestions().get(1);
        assertThat(added.getText()).isEqualTo("1 + 1?");
        assertThat(added.getPoints()).isEqualTo(2);
        assertThat(added.getQuestionOrder()).isEqualTo(5);
        assertThat(added.getType()).isEqualTo(QuestionType.MCQ);
        assertThat(added.getOptions()).extracting(QuestionOption::getText).containsExactly("3", "2");
        assertThat(added.getOptions()).extracting(QuestionOption::isCorrect).containsExactly(false, true);
    }

    @Test
    void addQuestion_shouldRefuseInvalidInput() {
        List<String> two = List.of("a", "b");
        assertThatThrownBy(() -> add(null, 1, two, 0)).hasMessageStartingWith("Question text");
        assertThatThrownBy(() -> add("x".repeat(1001), 1, two, 0)).hasMessageStartingWith("Question text");
        for (Integer points : Arrays.asList(null, 0, 101)) {
            assertThatThrownBy(() -> add("Q", points, two, 0)).hasMessageStartingWith("Points");
        }
        assertThatThrownBy(() -> add("Q", 1, null, 0)).hasMessageContaining("2 to 6 options");
        assertThatThrownBy(() -> add("Q", 1, List.of("a", " "), 0)).hasMessageContaining("2 to 6 options");
        assertThatThrownBy(() -> add("Q", 1, List.of("1", "2", "3", "4", "5", "6", "7"), 0))
                .hasMessageContaining("2 to 6 options");
        assertThatThrownBy(() -> add("Q", 1, List.of("a", "x".repeat(501)), 0)).hasMessageStartingWith("An option");
        assertThatThrownBy(() -> add("Q", 1, List.of("a", "A "), 0)).hasMessageContaining("the same");
        assertThatThrownBy(() -> add("Q", 1, two, null)).hasMessageContaining("as correct");
        assertThatThrownBy(() -> add("Q", 1, List.of("a", "b", ""), 2)).hasMessageContaining("as correct");
        assertThat(exam.getQuestions()).isEmpty();
    }

    @Test
    void questions_shouldNotChange_whileTheExamIsActive() {
        question(1, 1);
        exam.setActive(true);

        assertThatThrownBy(() -> add("Q", 1, List.of("a", "b"), 0)).hasMessage(ExamServiceImpl.STILL_ACTIVE);
        assertThatThrownBy(() -> service.deleteQuestion(10L, 1L, TEACHER)).hasMessage(ExamServiceImpl.STILL_ACTIVE);
        assertThat(exam.getQuestions()).hasSize(1);
    }

    @Test
    void questions_shouldNotChange_onceSomebodyHasTakenTheExam() {
        question(1, 1);
        when(attemptRepository.existsByExam_Course_CourseId(10L)).thenReturn(true);

        assertThatThrownBy(() -> add("Q", 1, List.of("a", "b"), 0)).hasMessage(ExamServiceImpl.LOCKED);
        assertThatThrownBy(() -> service.deleteQuestion(10L, 1L, TEACHER)).hasMessage(ExamServiceImpl.LOCKED);
    }

    @Test
    void deleteQuestion_shouldRemoveIt_orAnswerNotFound() {
        question(1, 1);

        assertThatThrownBy(() -> service.deleteQuestion(10L, 9L, TEACHER)).isInstanceOf(EntityNotFoundException.class);
        service.deleteQuestion(10L, 1L, TEACHER);

        assertThat(exam.getQuestions()).isEmpty();
    }

    // --- taking ------------------------------------------------------------------

    @Test
    void activeExam_shouldNotBeFound_whenOffOrInADraftOrMissing() {
        assertThatThrownBy(() -> service.getActiveExam(10L)).isInstanceOf(EntityNotFoundException.class);
        exam.setActive(true);
        assertThat(service.getActiveExam(10L)).isSameAs(exam);
        course.setStatus("DRAFT");
        assertThatThrownBy(() -> service.getActiveExam(10L)).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> service.getActiveExam(99L)).isInstanceOf(EntityNotFoundException.class);
    }

    @ParameterizedTest
    @CsvSource({"50, true", "50.01, false", "49.99, true"})
    void submit_shouldPass_fromTheMinimumGradeUp(double minimum, boolean passed) {
        exam.setActive(true);
        exam.setMinimumGrade(minimum);
        question(1, 2);
        question(2, 2);

        ExamAttempt attempt = service.submit(10L, STUDENT, Map.of(1L, List.of("11"), 2L, List.of("22")));

        assertThat(attempt.getScore()).isEqualTo(50.0);
        assertThat(attempt.isPassed()).isEqualTo(passed);
        assertThat(attempt.getAnswers()).extracting(ExamAnswer::getPoints).containsExactly(2.0, 0.0);
    }

    @Test
    void submit_shouldWeighPoints_roundTheScore_andGiveNothingForUnanswered() {
        exam.setActive(true);
        exam.setMinimumGrade(66.67);
        question(1, 2);
        question(2, 1);

        ExamAttempt attempt = service.submit(10L, STUDENT, Map.of(1L, List.of("11")));

        assertThat(attempt.getScore()).isEqualTo(66.67);
        assertThat(attempt.isPassed()).isTrue();
        assertThat(attempt.getAnswers()).hasSize(2);
    }

    @Test
    void submit_shouldGiveNothing_whenSeveralOptionsAreSentForAMultipleChoiceQuestion() {
        exam.setActive(true);
        question(1, 1);

        assertThat(service.submit(10L, STUDENT, Map.of(1L, List.of("11", "12"))).getScore()).isZero();
    }

    @Test
    void submit_shouldRefuseForeignQuestionsAndOptions() {
        exam.setActive(true);
        question(1, 1);
        question(2, 1);

        for (Map<Long, List<String>> bad : List.of(Map.of(9L, List.of("11")), Map.of(2L, List.of("11")))) {
            assertThatThrownBy(() -> service.submit(10L, STUDENT, bad)).hasMessage(ExamServiceImpl.BAD_ANSWER);
        }
        verify(attemptRepository, never()).save(any());
    }

    @Test
    void submit_shouldBeRefused_forManagers_enrolled_andPassedStudents() {
        exam.setActive(true);
        question(1, 1);

        when(courseAccessService.canManageCourse(course, STUDENT)).thenReturn(true);
        assertThatThrownBy(() -> service.submit(10L, STUDENT, Map.of())).hasMessage(ExamServiceImpl.CANNOT_TAKE);

        when(courseAccessService.canManageCourse(course, STUDENT)).thenReturn(false);
        when(enrollmentRepository.existsByStudent_EmailAndCourse_CourseId(STUDENT, 10L)).thenReturn(true);
        assertThatThrownBy(() -> service.submit(10L, STUDENT, Map.of())).hasMessage(ExamServiceImpl.CANNOT_TAKE);

        when(enrollmentRepository.existsByStudent_EmailAndCourse_CourseId(STUDENT, 10L)).thenReturn(false);
        when(attemptRepository.existsByExam_Course_CourseIdAndStudent_EmailAndPassedTrue(10L, STUDENT)).thenReturn(true);
        assertThatThrownBy(() -> service.submit(10L, STUDENT, Map.of())).hasMessage(ExamServiceImpl.CANNOT_TAKE);
        verify(attemptRepository, never()).save(any());
    }

    @Test
    void submit_shouldFail_whenTheUserOrAGraderIsMissing() {
        exam.setActive(true);
        question(1, 1);

        assertThatThrownBy(() -> service.submit(10L, "nobody@test.com", Map.of()))
                .isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> serviceWith(List.of()).submit(10L, STUDENT, Map.of()))
                .hasMessage("No grader for question type MCQ");
    }

    // --- enrolment -----------------------------------------------------------------

    @Test
    void enrolment_shouldBeBlocked_onlyByAnActiveExamThatIsNotPassed() {
        assertThat(service.isBlockedByExam(10L, STUDENT)).isFalse();
        service.ensureExamPassed(STUDENT, 10L);

        when(examRepository.existsByCourse_CourseIdAndActiveTrue(10L)).thenReturn(true);
        assertThat(service.isBlockedByExam(10L, null)).isTrue();
        assertThatThrownBy(() -> service.ensureExamPassed(STUDENT, 10L))
                .isInstanceOf(IllegalStateException.class).hasMessage(ExamServiceImpl.NOT_PASSED);

        when(attemptRepository.existsByExam_Course_CourseIdAndStudent_EmailAndPassedTrue(10L, STUDENT)).thenReturn(true);
        assertThat(service.isBlockedByExam(10L, STUDENT)).isFalse();
        service.ensureExamPassed(STUDENT, 10L);
    }

    @Test
    void reads_shouldComeFromTheRepositories() {
        List<ExamAttempt> attempts = List.of(new ExamAttempt());
        when(attemptRepository.findByExam_Course_CourseIdAndStudent_EmailOrderBySubmittedAtDesc(10L, STUDENT))
                .thenReturn(attempts);

        assertThat(service.getOwnAttempts(10L, STUDENT)).isEqualTo(attempts);
        assertThat(service.getExam(10L)).contains(exam);
    }

    // --- SCRUM-18: multiple select ---------------------------------------------------

    @Test
    void addQuestion_shouldAllowSeveralCorrectOptions_onlyForMultipleSelect() {
        List<String> three = List.of("a", "b", "c");
        assertThatThrownBy(() -> service.addQuestion(10L, TEACHER, QuestionType.MCQ, "Q", 1, three, List.of(0, 2)))
                .hasMessageContaining("exactly one correct option");

        service.addQuestion(10L, TEACHER, QuestionType.MSQ, "Q", 1, three, List.of(0, 2));

        ChoiceQuestion added = (ChoiceQuestion) exam.getQuestions().get(0);
        assertThat(added.getType()).isEqualTo(QuestionType.MSQ);
        assertThat(added.getOptions()).extracting(QuestionOption::isCorrect).containsExactly(true, false, true);
    }

    @Test
    void addQuestion_shouldRefuseABlankOptionMarkedAsCorrect() {
        // dropping it silently would leave a question with the wrong answer
        assertThatThrownBy(() -> service.addQuestion(10L, TEACHER, QuestionType.MSQ, "Q", 1,
                List.of("a", "b", ""), List.of(0, 2))).hasMessageContaining("as correct");
        assertThat(exam.getQuestions()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"31 32, 100", "31, 0", "31 33, 0", "31 32 33, 0", "'', 0"})
    void multipleSelect_shouldBeAllOrNothing(String selected, double score) {
        exam.setActive(true);
        MultipleSelectQuestion question = new MultipleSelectQuestion();
        question.setQuestionId(3L);
        question.setPoints(4);
        question.addOption("right", true);
        question.addOption("right too", true);
        question.addOption("wrong", false);
        for (int i = 0; i < 3; i++) {
            question.getOptions().get(i).setOptionId(31L + i);
        }
        exam.getQuestions().add(question);

        List<String> ids = selected.isEmpty() ? List.of() : List.of(selected.split(" "));
        assertThat(service.submit(10L, STUDENT, Map.of(3L, ids)).getScore()).isEqualTo(score);
    }

    // --- SCRUM-18: open questions ------------------------------------------------------

    private void openQuestion(long id, int points) {
        OpenQuestion question = new OpenQuestion();
        question.setQuestionId(id);
        question.setPoints(points);
        exam.getQuestions().add(question);
    }

    /** An attempt with one right choice (1 of 1 point) and an open answer (id 50) worth up to 3 points. */
    private ExamAttempt waitingAttempt() {
        exam.setActive(true);
        question(1, 1);
        openQuestion(2, 3);
        ExamAttempt attempt = service.submit(10L, STUDENT, Map.of(1L, List.of("11"), 2L, List.of("My answer")));
        attempt.getAnswers().get(1).setAnswerId(50L);
        lenient().when(attemptRepository.findById(5L)).thenReturn(Optional.of(attempt));
        return attempt;
    }

    @Test
    void addQuestion_shouldIgnoreOptions_forAnOpenQuestion() {
        service.addQuestion(10L, TEACHER, QuestionType.OEQ, "Why?", 5, List.of("", ""), null);
        assertThat(exam.getQuestions()).singleElement().isInstanceOf(OpenQuestion.class)
                .satisfies(q -> assertThat(q.getType()).isEqualTo(QuestionType.OEQ));
    }

    @Test
    void submit_shouldWaitForGrading_whenAnOpenQuestionIsAnswered() {
        ExamAttempt attempt = waitingAttempt();

        assertThat(attempt.isWaitingForGrading()).isTrue();
        assertThat(attempt.getScore()).isNull();
        assertThat(attempt.isPassed()).isFalse();
        assertThat(attempt.getAnswers()).extracting(ExamAnswer::getPoints).containsExactly(1.0, null);
        assertThat(attempt.getAnswers().get(1).getText()).isEqualTo("My answer");
    }

    @Test
    void submit_shouldNotWait_whenTheOpenAnswerIsMissingOrBlank() {
        exam.setActive(true);
        question(1, 1);
        openQuestion(2, 3);

        for (Map<Long, List<String>> answers : List.of(
                Map.of(1L, List.of("11")), Map.of(1L, List.of("11"), 2L, List.of(" \r\n ")))) {
            ExamAttempt attempt = service.submit(10L, STUDENT, answers);
            assertThat(attempt.getScore()).isEqualTo(25.0);
            assertThat(attempt.getAnswers().get(1).getText()).isNull();
        }
    }

    @Test
    void submit_shouldLimitOpenAnswers_countingALineBreakOnce() {
        exam.setActive(true);
        openQuestion(2, 3);

        String longest = "x".repeat(2499) + "\r\n" + "y".repeat(2500);
        assertThat(service.submit(10L, STUDENT, Map.of(2L, List.of(longest))).getAnswers().get(0).getText()).hasSize(5000);
        assertThatThrownBy(() -> service.submit(10L, STUDENT, Map.of(2L, List.of(longest + "z"))))
                .hasMessageContaining("at most 5000");
        assertThatThrownBy(() -> service.submit(10L, STUDENT, Map.of(2L, List.of("a", "b"))))
                .hasMessage(ExamServiceImpl.BAD_ANSWER);
    }

    @Test
    void submit_shouldBeRefused_whileAnAttemptWaitsForGrading() {
        exam.setActive(true);
        question(1, 1);
        when(attemptRepository.existsByExam_Course_CourseIdAndStudent_EmailAndScoreIsNull(10L, STUDENT)).thenReturn(true);

        assertThatThrownBy(() -> service.submit(10L, STUDENT, Map.of())).hasMessage(ExamServiceImpl.CANNOT_TAKE);
    }

    @ParameterizedTest
    @CsvSource({"3, 100, true", "1.5, 62.5, true", "0.5, 37.5, false", "0, 25, false"})
    void gradeAttempt_shouldSettleTheScore(double points, double score, boolean passed) {
        ExamAttempt attempt = waitingAttempt();

        service.gradeAttempt(10L, 5L, TEACHER, Map.of(50L, points));

        assertThat(attempt.isWaitingForGrading()).isFalse();
        assertThat(attempt.getScore()).isEqualTo(score);
        assertThat(attempt.isPassed()).isEqualTo(passed);
    }

    @Test
    void gradeAttempt_shouldUseTheMinimumGradeFromTheSubmission() {
        ExamAttempt attempt = waitingAttempt();   // submitted at the default minimum, 50
        exam.setMinimumGrade(90);

        service.gradeAttempt(10L, 5L, TEACHER, Map.of(50L, 1.5));

        assertThat(attempt.isPassed()).isTrue();
    }

    @Test
    void gradeAttempt_shouldRefuseMissingOrImpossiblePoints_andChangeNothing() {
        ExamAttempt attempt = waitingAttempt();

        for (Map<Long, Double> bad : List.of(Map.<Long, Double>of(), Map.of(50L, -1.0), Map.of(50L, 3.1),
                Map.of(50L, Double.NaN))) {
            assertThatThrownBy(() -> service.gradeAttempt(10L, 5L, TEACHER, bad))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("between 0");
        }
        assertThat(attempt.isWaitingForGrading()).isTrue();
        assertThat(attempt.getAnswers().get(1).getPoints()).isNull();
    }

    @Test
    void gradeAttempt_shouldBeFinal() {
        ExamAttempt attempt = waitingAttempt();
        service.gradeAttempt(10L, 5L, TEACHER, Map.of(50L, 3.0));

        assertThatThrownBy(() -> service.gradeAttempt(10L, 5L, TEACHER, Map.of(50L, 0.0)))
                .hasMessage(ExamServiceImpl.ALREADY_GRADED);
        assertThat(attempt.getScore()).isEqualTo(100.0);
    }

    @Test
    void gradeAttempt_shouldNotFindAnotherCoursesAttempt() {
        ExamAttempt attempt = waitingAttempt();
        Course other = new Course();
        other.setCourseId(11L);
        attempt.setExam(new Exam());
        attempt.getExam().setCourse(other);

        assertThatThrownBy(() -> service.gradeAttempt(10L, 5L, TEACHER, Map.of(50L, 3.0)))
                .isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> service.gradeAttempt(10L, 6L, TEACHER, Map.of()))
                .isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void grading_shouldBeOnlyForTheCourseTeacher() {
        doThrow(new AccessDeniedException("no")).when(courseAccessService).ensureCanManageCourse(course, TEACHER);

        assertThatThrownBy(() -> service.getAttemptsToGrade(10L, TEACHER)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.gradeAttempt(10L, 5L, TEACHER, Map.of())).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void attemptsToGrade_shouldComeFromTheRepository() {
        List<ExamAttempt> attempts = List.of(new ExamAttempt());
        when(attemptRepository.findByExam_Course_CourseIdAndScoreIsNullOrderBySubmittedAtAsc(10L)).thenReturn(attempts);
        when(attemptRepository.countByExam_Course_CourseIdAndScoreIsNull(10L)).thenReturn(1L);

        assertThat(service.getAttemptsToGrade(10L, TEACHER)).isEqualTo(attempts);
        assertThat(service.countAttemptsToGrade(10L)).isEqualTo(1);
    }

    // --- SCRUM-17: start and end time ------------------------------------------------

    /** Minutes from now; empty: no limit. */
    private static LocalDateTime in(Integer minutes) {
        return minutes == null ? null : LocalDateTime.now().plusMinutes(minutes);
    }

    @ParameterizedTest
    @CsvSource({",, OPEN", "-5, 5, OPEN", "-5,, OPEN", ", 5, OPEN", "5,, UPCOMING", "5, 10, UPCOMING",
            ", -5, CLOSED", "-10, -5, CLOSED", ", 0, CLOSED", "0,, OPEN"})
    void window_shouldFollowTheTimes(Integer opens, Integer closes, ExamWindow expected) {
        exam.setOpensAt(in(opens));
        exam.setClosesAt(in(closes));
        assertThat(exam.getWindow()).isEqualTo(expected);
    }

    @Test
    void saveSettings_shouldStoreAndClearTheTimes() {
        LocalDateTime start = LocalDateTime.of(2027, 1, 10, 9, 0);
        service.saveSettings(10L, TEACHER, 50.0, start, start.plusDays(1), false);
        assertThat(exam.getOpensAt()).isEqualTo(start);
        assertThat(exam.getClosesAt()).isEqualTo(start.plusDays(1));

        service.saveSettings(10L, TEACHER, 50.0, null, null, false);
        assertThat(exam.getOpensAt()).isNull();
        assertThat(exam.getClosesAt()).isNull();
    }

    @Test
    void saveSettings_shouldRefuseAnEndThatIsNotAfterTheStart() {
        LocalDateTime start = LocalDateTime.of(2027, 1, 10, 9, 0);
        for (LocalDateTime end : List.of(start, start.minusMinutes(1))) {
            assertThatThrownBy(() -> service.saveSettings(10L, TEACHER, 80.0, start, end, false))
                    .hasMessage(ExamServiceImpl.BAD_WINDOW);
        }
        assertThat(exam.getOpensAt()).isNull();
        assertThat(exam.getMinimumGrade()).isEqualTo(50.0);
    }

    @ParameterizedTest
    @CsvSource({"5,, The exam has not started yet.", ", -5, The exam is closed. Your answers were not saved."})
    void submit_shouldBeRefused_outsideTheWindow(Integer opens, Integer closes, String message) {
        exam.setActive(true);
        exam.setOpensAt(in(opens));
        exam.setClosesAt(in(closes));
        question(1, 1);

        assertThat(service.canTakeExam(10L, STUDENT)).isFalse();
        assertThatThrownBy(() -> service.submit(10L, STUDENT, Map.of(1L, List.of("11"))))
                .isInstanceOf(IllegalStateException.class).hasMessage(message);
        verify(attemptRepository, never()).save(any());
    }

    @Test
    void submit_shouldWork_insideTheWindow() {
        exam.setActive(true);
        exam.setOpensAt(in(-5));
        exam.setClosesAt(in(5));
        question(1, 1);

        assertThat(service.canTakeExam(10L, STUDENT)).isTrue();
        assertThat(service.submit(10L, STUDENT, Map.of(1L, List.of("11"))).isPassed()).isTrue();
    }

    @Test
    void gradeAttempt_shouldStillWork_afterTheEnd() {
        ExamAttempt attempt = waitingAttempt();
        exam.setClosesAt(in(-5));

        service.gradeAttempt(10L, 5L, TEACHER, Map.of(50L, 3.0));

        assertThat(attempt.isPassed()).isTrue();
    }

    // --- SCRUM-33: closing at the end ---------------------------------------------------

    @ParameterizedTest
    @CsvSource({"1, true", "20, true", "40, false"})
    void submit_shouldAllowAShortDelayAfterTheEnd(int secondsLate, boolean accepted) {
        exam.setActive(true);
        exam.setClosesAt(LocalDateTime.now().minusSeconds(secondsLate));
        question(1, 1);

        assertThat(service.canTakeExam(10L, STUDENT)).isFalse();   // the page never opens after the end
        if (accepted) {
            assertThat(service.submit(10L, STUDENT, Map.of(1L, List.of("11"))).isPassed()).isTrue();
        } else {
            assertThatThrownBy(() -> service.submit(10L, STUDENT, Map.of(1L, List.of("11"))))
                    .hasMessage(ExamServiceImpl.CLOSED);
        }
    }

    @Test
    void submit_shouldStillCheckTheStudent_duringTheDelay() {
        exam.setActive(true);
        exam.setClosesAt(LocalDateTime.now().minusSeconds(1));
        question(1, 1);
        when(attemptRepository.existsByExam_Course_CourseIdAndStudent_EmailAndPassedTrue(10L, STUDENT)).thenReturn(true);

        assertThatThrownBy(() -> service.submit(10L, STUDENT, Map.of())).hasMessage(ExamServiceImpl.CANNOT_TAKE);
    }

    @Test
    void secondsLeft_shouldCountToTheEnd_andStopAtZero() {
        assertThat(exam.getSecondsLeft()).isNull();
        exam.setClosesAt(in(-5));
        assertThat(exam.getSecondsLeft()).isZero();
        exam.setClosesAt(in(5));
        assertThat(exam.getSecondsLeft()).isBetween(295L, 300L);
        exam.setClosesAt(LocalDateTime.now().plusNanos(300_000_000));
        assertThat(exam.getSecondsLeft()).isLessThanOrEqualTo(1L);
    }
}
