package com.MarianFinweFeanor.Virtual_Teacher;

import com.MarianFinweFeanor.Virtual_Teacher.Controller.EnrollmentMvcController;
import com.MarianFinweFeanor.Virtual_Teacher.Controller.ExamMvcController;
import com.MarianFinweFeanor.Virtual_Teacher.Model.*;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.EnrollmentRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.*;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.security.Principal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** SCRUM-16: the exam pages and the exam on the course page. */
@ActiveProfiles("test")
@WebMvcTest({ExamMvcController.class, EnrollmentMvcController.class})
@AutoConfigureMockMvc(addFilters = false)
class ExamMvcTest {

    private static final String TEACHER = "tina@test.com";
    private static final String STUDENT = "anna@test.com";

    @Autowired private MockMvc mockMvc;

    @MockBean private ExamService examService;
    @MockBean private UserService userService;
    @MockBean private CourseService courseService;
    @MockBean private EnrollmentRepository enrollmentRepository;
    @MockBean private EnrollmentService enrollmentService;
    @MockBean private UserRepository userRepository;
    @MockBean private CourseAccessService courseAccessService;
    @MockBean private CourseResourceService courseResourceService;
    @MockBean private ResourceRequestService resourceRequestService;
    @MockBean private AttendanceService attendanceService;
    @MockBean private CoursePrerequisiteService prerequisiteService;
    @MockBean private CertificateService certificateService;

    private Course course;
    private Exam exam;

    @BeforeEach
    void setUp() {
        course = new Course();
        course.setCourseId(10L);
        course.setTitle("Java");
        course.setTopic("Programming");
        course.setStatus("PUBLISHED");

        exam = new Exam();
        exam.setCourse(course);
        exam.setMinimumGrade(60);
        MultipleChoiceQuestion question = new MultipleChoiceQuestion();
        question.setQuestionId(7L);
        question.setText("What is 1 < 2?");
        question.addOption("true", true);
        question.addOption("false", false);
        question.getOptions().get(0).setOptionId(71L);
        question.getOptions().get(1).setOptionId(72L);
        exam.getQuestions().add(question);

        given(courseService.getCourseById(10L)).willReturn(Optional.of(course));
        given(examService.getExam(10L)).willReturn(Optional.of(exam));
        given(examService.getActiveExam(10L)).willReturn(exam);
        given(examService.getManagedExam(10L, TEACHER)).willReturn(exam);
    }

    private Principal loggedIn(String email, UserRole role) {
        User user = new User();
        user.setEmail(email);
        user.setFirstName("First");
        user.setLastName("Last");
        user.setRole(role);
        user.setTeacherApproved(true);
        given(userRepository.findByEmail(email)).willReturn(Optional.of(user));
        given(userService.findByEmail(email)).willReturn(user);
        given(userService.getEnrolledCourses(email)).willReturn(Set.of());
        return new TestingAuthenticationToken(email, "n/a", "ROLE_" + role.name());
    }

    private Principal student() { return loggedIn(STUDENT, UserRole.STUDENT); }
    private Principal teacher() { return loggedIn(TEACHER, UserRole.TEACHER); }

    private static ExamAttempt attempt(double score, boolean passed) {
        ExamAttempt attempt = new ExamAttempt();
        attempt.setScore(score);
        attempt.setPassed(passed);
        attempt.setSubmittedAt(LocalDateTime.of(2026, 12, 23, 10, 0));
        return attempt;
    }

    // --- taking --------------------------------------------------------------------

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void examPage_shouldShowQuestionsAndAttempts_butNotTheCorrectAnswer() throws Exception {
        given(examService.canTakeExam(10L, STUDENT)).willReturn(true);
        given(examService.getOwnAttempts(10L, STUDENT)).willReturn(List.of(attempt(40.0, false)));

        mockMvc.perform(get("/courses/10/exam").principal(student()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("What is 1 &lt; 2?")))
                .andExpect(content().string(containsString("name=\"question_7\"")))
                .andExpect(content().string(containsString("value=\"71\"")))
                .andExpect(content().string(containsString("40.0%")))
                .andExpect(content().string(containsString("Not passed")))
                .andExpect(content().string(not(containsString("Correct"))));
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void examPage_shouldHaveNoForm_whenTheStudentCannotTakeIt() throws Exception {
        mockMvc.perform(get("/courses/10/exam").principal(student()))
                .andExpect(content().string(containsString("exam-closed")))
                .andExpect(content().string(not(containsString("exam-form"))));
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void examPage_shouldSendManagersToTheManagePage() throws Exception {
        given(courseAccessService.canManageCourse(course, TEACHER)).willReturn(true);
        mockMvc.perform(get("/courses/10/exam").principal(teacher()))
                .andExpect(redirectedUrl("/courses/10/exam/manage"));
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void examPage_shouldAnswer404_withoutAnActiveExam() throws Exception {
        given(examService.getActiveExam(10L)).willThrow(new EntityNotFoundException("Entrance exam of course", 10L));
        mockMvc.perform(get("/courses/10/exam").principal(student())).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void submit_shouldSendAPassingStudentBackToTheCourse() throws Exception {
        given(examService.submit(10L, STUDENT, Map.of(7L, List.of(71L)))).willReturn(attempt(100.0, true));

        mockMvc.perform(post("/courses/10/exam").principal(student()).param("question_7", "71").param("_csrf", "x"))
                .andExpect(redirectedUrl("/courses/10"))
                .andExpect(flash().attribute("msg", "You passed with 100.0%. You can enroll now."));
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void submit_shouldSendAFailingStudentBackToTheExam() throws Exception {
        given(examService.submit(any(), any(), any())).willReturn(attempt(0.0, false));

        mockMvc.perform(post("/courses/10/exam").principal(student()))
                .andExpect(redirectedUrl("/courses/10/exam"))
                .andExpect(flash().attribute("error", "You scored 0.0%. You can try again."));
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void submit_shouldShowWhyItWasRefused() throws Exception {
        given(examService.submit(any(), any(), any())).willThrow(new IllegalStateException("No."));
        mockMvc.perform(post("/courses/10/exam").principal(student()))
                .andExpect(flash().attribute("error", "No."));
        mockMvc.perform(post("/courses/10/exam").principal(student()).param("question_7", "abc"))
                .andExpect(redirectedUrl("/courses/10/exam"))
                .andExpect(flash().attribute("error", "The answers could not be read. Please try again."));
    }

    // --- managing --------------------------------------------------------------------

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void managePage_shouldShowAnswersAndForms_whileTheExamCanChange() throws Exception {
        mockMvc.perform(get("/courses/10/exam/manage").principal(teacher()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Correct")))
                .andExpect(content().string(containsString("add-question-form")))
                .andExpect(content().string(containsString("/questions/7/delete")));
        verify(userService).ensureApprovedTeacher(TEACHER);
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void managePage_shouldHideQuestionForms_whenLockedOrActive() throws Exception {
        exam.setActive(true);
        mockMvc.perform(get("/courses/10/exam/manage").principal(teacher()))
                .andExpect(content().string(containsString("id=\"exam-active\"")))
                .andExpect(content().string(not(containsString("add-question-form"))));

        exam.setActive(false);
        given(examService.hasAttempts(10L)).willReturn(true);
        mockMvc.perform(get("/courses/10/exam/manage").principal(teacher()))
                .andExpect(content().string(containsString("id=\"exam-locked\"")))
                .andExpect(content().string(not(containsString("add-question-form"))))
                .andExpect(content().string(not(containsString("/questions/7/delete"))));
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void saveSettings_shouldSaveOrSayWhyNot() throws Exception {
        mockMvc.perform(post("/courses/10/exam/manage").principal(teacher())
                        .param("minimumGrade", "70").param("active", "true"))
                .andExpect(redirectedUrl("/courses/10/exam/manage"))
                .andExpect(flash().attributeExists("msg"));
        verify(examService).saveSettings(10L, TEACHER, 70.0, true);

        willThrow(new IllegalArgumentException("Bad.")).given(examService).saveSettings(10L, TEACHER, null, false);
        mockMvc.perform(post("/courses/10/exam/manage").principal(teacher()))
                .andExpect(flash().attribute("error", "Bad."));
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void addQuestion_shouldKeepCommasInOptions() throws Exception {
        mockMvc.perform(post("/courses/10/exam/manage/questions").principal(teacher())
                        .param("text", "Q").param("points", "2").param("correctOption", "1")
                        .param("option", "a, b", "c"))
                .andExpect(redirectedUrl("/courses/10/exam/manage"))
                .andExpect(flash().attribute("msg", "Question added."));
        verify(examService).addMultipleChoiceQuestion(10L, TEACHER, "Q", 2, List.of("a, b", "c"), 1);

        willThrow(new IllegalArgumentException("Bad.")).given(examService)
                .addMultipleChoiceQuestion(10L, TEACHER, null, null, List.of(), null);
        mockMvc.perform(post("/courses/10/exam/manage/questions").principal(teacher()))
                .andExpect(flash().attribute("error", "Bad."));
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void deleteQuestion_shouldRemoveItOrSayWhyNot() throws Exception {
        mockMvc.perform(post("/courses/10/exam/manage/questions/7/delete").principal(teacher()))
                .andExpect(flash().attribute("msg", "Question removed."));
        verify(examService).deleteQuestion(10L, 7L, TEACHER);

        willThrow(new IllegalArgumentException("Locked.")).given(examService).deleteQuestion(10L, 7L, TEACHER);
        mockMvc.perform(post("/courses/10/exam/manage/questions/7/delete").principal(teacher()))
                .andExpect(flash().attribute("error", "Locked."));
    }

    // --- the course page ----------------------------------------------------------------

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void coursePage_shouldOfferTheExamInsteadOfEnroll_untilItIsPassed() throws Exception {
        exam.setActive(true);
        given(examService.isBlockedByExam(10L, STUDENT)).willReturn(true);
        mockMvc.perform(get("/courses/10").principal(student()))
                .andExpect(content().string(containsString("take-exam-link")))
                .andExpect(content().string(containsString("60%")))
                .andExpect(content().string(not(containsString("/courses/10/enroll"))));

        given(examService.isBlockedByExam(10L, STUDENT)).willReturn(false);
        mockMvc.perform(get("/courses/10").principal(student()))
                .andExpect(content().string(containsString("exam-passed")))
                .andExpect(content().string(containsString("/courses/10/enroll")))
                .andExpect(content().string(not(containsString("take-exam-link"))));
    }

    @Test
    void coursePage_shouldNotMentionAnInactiveExam() throws Exception {
        mockMvc.perform(get("/courses/10"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("course-exam"))));
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void coursePage_shouldLinkToTheManagePage_forTheCourseTeacher() throws Exception {
        given(courseAccessService.canManageCourse(any(), any())).willReturn(true);
        mockMvc.perform(get("/courses/10").principal(teacher()))
                .andExpect(content().string(containsString("manage-exam-link")));
    }
}
