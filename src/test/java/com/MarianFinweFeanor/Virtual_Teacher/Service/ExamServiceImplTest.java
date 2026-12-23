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
        service = serviceWith(List.of(new MultipleChoiceGrader()));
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
        service.addMultipleChoiceQuestion(10L, TEACHER, text, points, options, correct);
    }

    // --- managing ----------------------------------------------------------------

    @Test
    void managing_shouldBeRefused_forAnotherTeacher() {
        doThrow(new AccessDeniedException("no")).when(courseAccessService).ensureCanManageCourse(course, TEACHER);

        assertThatThrownBy(() -> service.getManagedExam(10L, TEACHER)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.saveSettings(10L, TEACHER, 50.0, false)).isInstanceOf(AccessDeniedException.class);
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

        service.saveSettings(10L, TEACHER, 70.0, false);

        verify(examRepository).save(argThat(e -> e.getCourse() == course && e.getMinimumGrade() == 70.0 && !e.isActive()));
    }

    @Test
    void saveSettings_shouldRefuseABadMinimumGrade() {
        for (Double bad : Arrays.asList(null, 0.0, 100.5, Double.NaN)) {
            assertThatThrownBy(() -> service.saveSettings(10L, TEACHER, bad, false))
                    .hasMessage(ExamServiceImpl.BAD_MINIMUM);
        }
    }

    @Test
    void saveSettings_shouldActivateOnlyAnExamWithQuestions() {
        assertThatThrownBy(() -> service.saveSettings(10L, TEACHER, 50.0, true))
                .hasMessage(ExamServiceImpl.NO_QUESTIONS);
        assertThat(exam.isActive()).isFalse();

        question(1, 1);
        service.saveSettings(10L, TEACHER, 50.0, true);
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

        ExamAttempt attempt = service.submit(10L, STUDENT, Map.of(1L, List.of(11L), 2L, List.of(22L)));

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

        ExamAttempt attempt = service.submit(10L, STUDENT, Map.of(1L, List.of(11L)));

        assertThat(attempt.getScore()).isEqualTo(66.67);
        assertThat(attempt.isPassed()).isTrue();
        assertThat(attempt.getAnswers()).hasSize(2);
    }

    @Test
    void submit_shouldGiveNothing_whenSeveralOptionsAreSentForAMultipleChoiceQuestion() {
        exam.setActive(true);
        question(1, 1);

        assertThat(service.submit(10L, STUDENT, Map.of(1L, List.of(11L, 12L))).getScore()).isZero();
    }

    @Test
    void submit_shouldRefuseForeignQuestionsAndOptions() {
        exam.setActive(true);
        question(1, 1);
        question(2, 1);

        for (Map<Long, List<Long>> bad : List.of(Map.of(9L, List.of(11L)), Map.of(2L, List.of(11L)))) {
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
}
