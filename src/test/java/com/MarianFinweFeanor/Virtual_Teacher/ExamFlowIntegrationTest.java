package com.MarianFinweFeanor.Virtual_Teacher;

import com.MarianFinweFeanor.Virtual_Teacher.Model.*;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.ExamAttemptRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.*;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.EnrollmentService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.ExamService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** SCRUM-16: writing, failing, retaking and passing an entrance exam against a real (in-memory) database. */
@DataJpaTest
@ActiveProfiles("test")
@Import({ExamServiceImpl.class, ChoiceGrader.class, OpenQuestionGrader.class, EnrollmentServiceImpl.class,
        CoursePrerequisiteServiceImpl.class, CourseAccessServiceImpl.class, CertificateServiceImpl.class})
class ExamFlowIntegrationTest {

    private static final String TEACHER = "teacher@test.com";
    private static final String ANNA = "anna@test.com";

    @Autowired private TestEntityManager em;
    @Autowired private ExamService examService;
    @Autowired private EnrollmentService enrollmentService;
    @Autowired private ExamAttemptRepository attemptRepository;

    private Long courseId;

    @BeforeEach
    void setUp() {
        User teacher = user(TEACHER, UserRole.TEACHER);
        user(ANNA, UserRole.STUDENT);
        Course course = new Course();
        course.setTitle("Java");
        course.setTopic("Programming");
        course.setStatus("PUBLISHED");
        course.setTeacher(teacher);
        em.persist(course);
        courseId = course.getCourseId();
        flushAndClear();
    }

    @Test
    void aStudentCanFail_retake_pass_andOnlyThenEnroll() {
        examService.addQuestion(courseId, TEACHER, QuestionType.MCQ, "1 + 1?", 1, List.of("2", "3", ""), List.of(0));
        flushAndClear();
        examService.addQuestion(courseId, TEACHER, QuestionType.MCQ, "2 + 2?", 3, List.of("5", "4"), List.of(1));
        flushAndClear();
        examService.saveSettings(courseId, TEACHER, 60.0, null, null, true);
        flushAndClear();

        assertThat(examService.getActiveExam(courseId).getQuestions())
                .extracting(ExamQuestion::getText).containsExactly("1 + 1?", "2 + 2?");   // stored once, in order
        assertThatThrownBy(() -> enrollmentService.enroll(ANNA, courseId)).isInstanceOf(IllegalStateException.class);

        ExamAttempt failed = examService.submit(courseId, ANNA, answers("2", "5"));
        flushAndClear();
        assertThat(failed.getScore()).isEqualTo(25.0);
        assertThat(failed.isPassed()).isFalse();
        assertThatThrownBy(() -> enrollmentService.enroll(ANNA, courseId)).isInstanceOf(IllegalStateException.class);

        ExamAttempt passed = examService.submit(courseId, ANNA, answers("3", "4"));
        flushAndClear();
        assertThat(passed.getScore()).isEqualTo(75.0);
        assertThat(passed.isPassed()).isTrue();

        enrollmentService.enroll(ANNA, courseId);
        flushAndClear();
        assertThat(enrollmentService.isEnrolled(ANNA, courseId)).isTrue();

        assertThat(examService.getOwnAttempts(courseId, ANNA)).hasSize(2);
        assertThat(attemptRepository.findById(passed.getAttemptId()).orElseThrow().getAnswers())
                .flatExtracting(ExamAnswer::getSelectedOptions)
                .extracting(o -> ((QuestionOption) o).getText()).containsExactlyInAnyOrder("3", "4");
    }

    @Test
    void aQuestionCanBeRemoved_whileNobodyHasTakenTheExam() {
        examService.addQuestion(courseId, TEACHER, QuestionType.MCQ, "1 + 1?", 1, List.of("2", "3"), List.of(0));
        flushAndClear();
        Exam exam = examService.getExam(courseId).orElseThrow();

        examService.deleteQuestion(courseId, exam.getQuestions().get(0).getQuestionId(), TEACHER);
        flushAndClear();

        assertThat(examService.getExam(courseId).orElseThrow().getQuestions()).isEmpty();
    }

    // SCRUM-18
    @Test
    void anOpenAnswerWaitsForTheTeacher_thenDecidesTheResult() {
        examService.addQuestion(courseId, TEACHER, QuestionType.MSQ, "Even?", 1, List.of("2", "3", "4"), List.of(0, 2));
        examService.addQuestion(courseId, TEACHER, QuestionType.OEQ, "Why?", 3, List.of(), null);
        examService.saveSettings(courseId, TEACHER, 60.0, null, null, true);
        flushAndClear();

        List<ExamQuestion> questions = examService.getActiveExam(courseId).getQuestions();
        List<QuestionOption> options = ((ChoiceQuestion) questions.get(0)).getOptions();
        Long attemptId = examService.submit(courseId, ANNA, Map.of(
                questions.get(0).getQuestionId(),
                List.of(options.get(0).getOptionId().toString(), options.get(2).getOptionId().toString()),
                questions.get(1).getQuestionId(), List.of("Because."))).getAttemptId();
        flushAndClear();

        assertThat(examService.isWaitingForGrading(courseId, ANNA)).isTrue();
        assertThat(examService.canTakeExam(courseId, ANNA)).isFalse();
        assertThatThrownBy(() -> enrollmentService.enroll(ANNA, courseId)).isInstanceOf(IllegalStateException.class);
        assertThat(examService.countAttemptsToGrade(courseId)).isEqualTo(1);
        ExamAnswer open = examService.getAttemptsToGrade(courseId, TEACHER).get(0).getAnswers().stream()
                .filter(a -> a.getPoints() == null).findFirst().orElseThrow();
        assertThat(open.getText()).isEqualTo("Because.");

        examService.gradeAttempt(courseId, attemptId, TEACHER, Map.of(open.getAnswerId(), 2.0));
        flushAndClear();

        assertThat(attemptRepository.findById(attemptId).orElseThrow().getScore()).isEqualTo(75.0);
        assertThat(examService.countAttemptsToGrade(courseId)).isZero();
        enrollmentService.enroll(ANNA, courseId);
        assertThat(enrollmentService.isEnrolled(ANNA, courseId)).isTrue();
    }

    // SCRUM-17
    @Test
    void afterTheEnd_onlyAStudentWhoPassedCanEnroll() {
        user("boris@test.com", UserRole.STUDENT);
        examService.addQuestion(courseId, TEACHER, QuestionType.MCQ, "1 + 1?", 1, List.of("2", "3"), List.of(0));
        LocalDateTime now = LocalDateTime.now();
        examService.saveSettings(courseId, TEACHER, 60.0, now.minusHours(1), now.plusHours(1), true);
        flushAndClear();
        examService.submit(courseId, ANNA, answers("2"));
        examService.saveSettings(courseId, TEACHER, 60.0, now.minusHours(1), now.minusMinutes(1), true);
        flushAndClear();

        assertThat(examService.getActiveExam(courseId).getWindow()).isEqualTo(ExamWindow.CLOSED);
        assertThatThrownBy(() -> examService.submit(courseId, "boris@test.com", answers("2")))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> enrollmentService.enroll("boris@test.com", courseId))
                .isInstanceOf(IllegalStateException.class);
        enrollmentService.enroll(ANNA, courseId);
        assertThat(enrollmentService.isEnrolled(ANNA, courseId)).isTrue();
    }

    /** The chosen option texts, one per question in order. */
    private Map<Long, List<String>> answers(String... texts) {
        Map<Long, List<String>> answers = new HashMap<>();
        List<ExamQuestion> questions = examService.getActiveExam(courseId).getQuestions();
        for (int i = 0; i < texts.length; i++) {
            String text = texts[i];
            answers.put(questions.get(i).getQuestionId(), ((ChoiceQuestion) questions.get(i)).getOptions().stream()
                    .filter(o -> o.getText().equals(text)).map(o -> o.getOptionId().toString()).toList());
        }
        return answers;
    }

    private User user(String email, UserRole role) {
        User user = new User();
        user.setEmail(email);
        user.setPassword("secret");
        user.setFirstName("First");
        user.setLastName("Last");
        user.setRole(role);
        user.setStatus("ACTIVE");
        user.setTeacherApproved(role == UserRole.TEACHER);
        return em.persist(user);
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }
}
