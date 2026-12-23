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

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** SCRUM-16: writing, failing, retaking and passing an entrance exam against a real (in-memory) database. */
@DataJpaTest
@ActiveProfiles("test")
@Import({ExamServiceImpl.class, MultipleChoiceGrader.class, EnrollmentServiceImpl.class,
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
        examService.addMultipleChoiceQuestion(courseId, TEACHER, "1 + 1?", 1, List.of("2", "3", ""), 0);
        flushAndClear();
        examService.addMultipleChoiceQuestion(courseId, TEACHER, "2 + 2?", 3, List.of("5", "4"), 1);
        flushAndClear();
        examService.saveSettings(courseId, TEACHER, 60.0, true);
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
        examService.addMultipleChoiceQuestion(courseId, TEACHER, "1 + 1?", 1, List.of("2", "3"), 0);
        flushAndClear();
        Exam exam = examService.getExam(courseId).orElseThrow();

        examService.deleteQuestion(courseId, exam.getQuestions().get(0).getQuestionId(), TEACHER);
        flushAndClear();

        assertThat(examService.getExam(courseId).orElseThrow().getQuestions()).isEmpty();
    }

    /** The chosen option texts, one per question in order. */
    private Map<Long, List<Long>> answers(String... texts) {
        Map<Long, List<Long>> answers = new HashMap<>();
        List<ExamQuestion> questions = examService.getActiveExam(courseId).getQuestions();
        for (int i = 0; i < texts.length; i++) {
            String text = texts[i];
            answers.put(questions.get(i).getQuestionId(), ((ChoiceQuestion) questions.get(i)).getOptions().stream()
                    .filter(o -> o.getText().equals(text)).map(QuestionOption::getOptionId).toList());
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
