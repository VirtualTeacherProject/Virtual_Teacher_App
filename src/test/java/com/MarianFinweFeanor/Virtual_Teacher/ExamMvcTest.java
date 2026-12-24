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
    @MockBean private com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseGroupService courseGroupService;   // SCRUM-30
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

    private static ExamAttempt attempt(Double score, boolean passed) {
        ExamAttempt attempt = new ExamAttempt();
        attempt.setExam(new Exam());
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
        given(examService.submit(10L, STUDENT, Map.of(7L, List.of("71")))).willReturn(attempt(100.0, true));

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
        mockMvc.perform(post("/courses/10/exam").principal(student()).param("question_x", "1"))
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
        verify(examService).saveSettings(10L, TEACHER, 70.0, null, null, true);

        willThrow(new IllegalArgumentException("Bad.")).given(examService).saveSettings(10L, TEACHER, null, null, null, false);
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
        verify(examService).addQuestion(10L, TEACHER, QuestionType.MCQ, "Q", 2, List.of("a, b", "c"), List.of(1));

        willThrow(new IllegalArgumentException("Bad.")).given(examService)
                .addQuestion(10L, TEACHER, QuestionType.MCQ, null, null, List.of(), null);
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

    // --- SCRUM-18 ---------------------------------------------------------------------------

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void examPage_shouldUseTheRightInputForEachQuestionType() throws Exception {
        given(examService.canTakeExam(10L, STUDENT)).willReturn(true);
        mockMvc.perform(get("/courses/10/exam").principal(student()))
                .andExpect(content().string(containsString("type=\"radio\"")))
                .andExpect(content().string(not(containsString("type=\"checkbox\""))));

        MultipleSelectQuestion select = new MultipleSelectQuestion();
        select.setQuestionId(8L);
        select.addOption("a", true);
        select.getOptions().get(0).setOptionId(81L);
        OpenQuestion open = new OpenQuestion();
        open.setQuestionId(9L);
        exam.getQuestions().clear();
        exam.getQuestions().addAll(List.of(select, open));
        mockMvc.perform(get("/courses/10/exam").principal(student()))
                .andExpect(content().string(containsString("type=\"checkbox\"")))
                .andExpect(content().string(not(containsString("type=\"radio\""))))
                .andExpect(content().string(containsString("name=\"question_9\" maxlength=\"5000\"")));
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void examPage_shouldSayThatTheAttemptWaits() throws Exception {
        given(examService.isWaitingForGrading(10L, STUDENT)).willReturn(true);
        given(examService.getOwnAttempts(10L, STUDENT)).willReturn(List.of(attempt(null, false)));

        mockMvc.perform(get("/courses/10/exam").principal(student()))
                .andExpect(content().string(containsString("exam-waiting")))
                .andExpect(content().string(containsString("Waiting for grading")))
                .andExpect(content().string(not(containsString("null%"))))
                .andExpect(content().string(not(containsString("exam-closed"))))
                .andExpect(content().string(not(containsString("exam-form"))));
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void submit_shouldSayThatTheTeacherGrades() throws Exception {
        given(examService.submit(10L, STUDENT, Map.of(9L, List.of("a, b")))).willReturn(attempt(null, false));
        mockMvc.perform(post("/courses/10/exam").principal(student()).param("question_9", "a, b"))
                .andExpect(redirectedUrl("/courses/10/exam"))
                .andExpect(flash().attribute("msg", "Exam submitted. Your teacher will grade the open questions."));
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void gradingPage_shouldShowOnlyTheOpenAnswers_escaped() throws Exception {
        ExamAttempt attempt = attempt(null, false);
        attempt.setAttemptId(5L);
        User anna = new User();
        anna.setFirstName("Anna");
        anna.setLastName("A");
        attempt.setStudent(anna);
        OpenQuestion open = new OpenQuestion();
        open.setText("Why?");
        open.setPoints(3);
        ExamAnswer waiting = new ExamAnswer();
        waiting.setAnswerId(50L);
        waiting.setQuestion(open);
        waiting.setText("<script>alert(1)</script>");
        ExamAnswer done = new ExamAnswer();
        done.setAnswerId(51L);
        done.setQuestion(exam.getQuestions().get(0));
        done.setPoints(1.0);
        attempt.getAnswers().addAll(List.of(waiting, done));
        given(examService.getAttemptsToGrade(10L, TEACHER)).willReturn(List.of(attempt));

        mockMvc.perform(get("/courses/10/exam/manage/grading").principal(teacher()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/exam/manage/grading/5")))
                .andExpect(content().string(containsString("name=\"points_50\"")))
                .andExpect(content().string(containsString("max=\"3\"")))
                .andExpect(content().string(containsString("&lt;script&gt;alert(1)")))
                .andExpect(content().string(not(containsString("points_51"))));
        verify(userService).ensureApprovedTeacher(TEACHER);
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void grading_shouldSaveThePoints_orSayWhyNot() throws Exception {
        given(examService.gradeAttempt(10L, 5L, TEACHER, Map.of(50L, 2.5))).willReturn(attempt(75.0, true));
        String url = "/courses/10/exam/manage/grading/5";
        mockMvc.perform(post(url).principal(teacher()).param("points_50", "2.5").param("_csrf", "x"))
                .andExpect(redirectedUrl("/courses/10/exam/manage/grading"))
                .andExpect(flash().attribute("msg", "Graded: 75.0%, passed."));

        mockMvc.perform(post(url).principal(teacher()).param("points_50", ""))
                .andExpect(flash().attribute("error", "Points must be numbers."));

        given(examService.gradeAttempt(10L, 5L, TEACHER, Map.of())).willThrow(new IllegalArgumentException("Bad."));
        mockMvc.perform(post(url).principal(teacher())).andExpect(flash().attribute("error", "Bad."));
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void teacherPages_shouldPointToAttemptsThatNeedGrading() throws Exception {
        given(courseAccessService.canManageCourse(any(), any())).willReturn(true);
        given(examService.countAttemptsToGrade(10L)).willReturn(2L);
        mockMvc.perform(get("/courses/10").principal(teacher()))
                .andExpect(content().string(containsString("2 to grade")));
        mockMvc.perform(get("/courses/10/exam/manage").principal(teacher()))
                .andExpect(content().string(containsString("Grade open answers (2)")));
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void coursePage_shouldSayThatTheExamIsBeingGraded() throws Exception {
        exam.setActive(true);
        given(examService.isBlockedByExam(10L, STUDENT)).willReturn(true);
        given(examService.isWaitingForGrading(10L, STUDENT)).willReturn(true);
        mockMvc.perform(get("/courses/10").principal(student()))
                .andExpect(content().string(containsString("Entrance exam is being graded")))
                .andExpect(content().string(not(containsString("/courses/10/enroll"))));
    }

    // --- SCRUM-17 ---------------------------------------------------------------------------

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void saveSettings_shouldReadTheTimes_andTreatEmptyAsNoLimit() throws Exception {
        mockMvc.perform(post("/courses/10/exam/manage").principal(teacher())
                        .param("minimumGrade", "70").param("opensAt", "2027-01-10T09:00").param("closesAt", ""))
                .andExpect(flash().attributeExists("msg"));
        verify(examService).saveSettings(10L, TEACHER, 70.0, LocalDateTime.of(2027, 1, 10, 9, 0), null, false);
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void managePage_shouldShowTheTimes_andWarnWhenNobodyCanTakeTheExam() throws Exception {
        exam.setActive(true);
        mockMvc.perform(get("/courses/10/exam/manage").principal(teacher()))
                .andExpect(content().string(not(containsString("exam-not-open"))));

        exam.setOpensAt(LocalDateTime.of(2020, 1, 10, 9, 0));
        exam.setClosesAt(LocalDateTime.of(2020, 1, 11, 9, 30));
        mockMvc.perform(get("/courses/10/exam/manage").principal(teacher()))
                .andExpect(content().string(containsString("value=\"2020-01-10T09:00\"")))
                .andExpect(content().string(containsString("value=\"2020-01-11T09:30\"")))
                .andExpect(content().string(containsString("exam-not-open")))
                .andExpect(content().string(containsString("The exam is closed")));
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void studentPages_shouldShowTheStart_andNoQuestionsBeforeIt() throws Exception {
        exam.setActive(true);
        exam.setOpensAt(LocalDateTime.of(2099, 1, 10, 9, 0));
        given(examService.isBlockedByExam(10L, STUDENT)).willReturn(true);

        mockMvc.perform(get("/courses/10/exam").principal(student()))
                .andExpect(content().string(containsString("The exam has not started yet.")))
                .andExpect(content().string(containsString("10 Jan 2099 09:00")))
                .andExpect(content().string(not(containsString("What is 1"))))
                .andExpect(content().string(not(containsString("exam-closed"))));
        mockMvc.perform(get("/courses/10").principal(student()))
                .andExpect(content().string(containsString("Entrance exam has not started")))
                .andExpect(content().string(containsString("10 Jan 2099 09:00")));
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void studentPages_shouldSayThatTheExamIsClosed() throws Exception {
        exam.setActive(true);
        exam.setClosesAt(LocalDateTime.of(2020, 1, 11, 9, 0));
        given(examService.isBlockedByExam(10L, STUDENT)).willReturn(true);

        mockMvc.perform(get("/courses/10/exam").principal(student()))
                .andExpect(content().string(containsString("The exam is closed.")))
                .andExpect(content().string(not(containsString("exam-form"))));
        mockMvc.perform(get("/courses/10").principal(student()))
                .andExpect(content().string(containsString("Entrance exam is closed")))
                .andExpect(content().string(not(containsString("/courses/10/enroll"))));
    }

    // --- SCRUM-33 ---------------------------------------------------------------------------

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void examPage_shouldCarryTheSecondsLeft_onlyWhenTheExamHasAnEnd() throws Exception {
        given(examService.canTakeExam(10L, STUDENT)).willReturn(true);
        mockMvc.perform(get("/courses/10/exam").principal(student()))
                .andExpect(content().string(containsString("exam-countdown")))
                .andExpect(content().string(not(containsString("data-seconds-left"))));

        exam.setClosesAt(LocalDateTime.now().plusHours(1));
        mockMvc.perform(get("/courses/10/exam").principal(student()))
                .andExpect(content().string(containsString("data-seconds-left=\"3")))
                .andExpect(content().string(containsString("data-url=\"/courses/10/exam/time-left\"")));
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void timeLeft_shouldBeJson() throws Exception {
        mockMvc.perform(get("/courses/10/exam/time-left").principal(student()))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"secondsLeft\":null}"));
        exam.setClosesAt(LocalDateTime.of(2020, 1, 1, 9, 0));
        mockMvc.perform(get("/courses/10/exam/time-left").principal(student()))
                .andExpect(content().json("{\"secondsLeft\":0}"));
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void submit_shouldNotOfferARetake_onceTheExamIsClosed() throws Exception {
        ExamAttempt failed = attempt(10.0, false);
        failed.getExam().setClosesAt(LocalDateTime.of(2020, 1, 1, 9, 0));
        given(examService.submit(any(), any(), any())).willReturn(failed);
        mockMvc.perform(post("/courses/10/exam").principal(student()))
                .andExpect(flash().attribute("error", "You scored 10.0%. The exam is closed now."));
    }
}
