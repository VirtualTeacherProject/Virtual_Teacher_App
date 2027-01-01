package com.MarianFinweFeanor.Virtual_Teacher;

import com.MarianFinweFeanor.Virtual_Teacher.Model.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * Audit issue 23: anyone can register as a teacher, so until an admin approves them such a user may
 * do and see no more than a student. This calls every route of the application as both, on a
 * published and on a draft course neither has anything to do with, and compares the answers.
 * New routes are included automatically; one that answers 400 needs its parameter in PARAMS or JSON.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {"spring.datasource.url=jdbc:h2:mem:routes;DB_CLOSE_DELAY=-1",
        "app.upload.dir=target/test-uploads"})
class UnapprovedTeacherAccessTest {

    static final String STUDENT = "sam@test.com";
    static final String PENDING = "pending@test.com";
    static final String OTHER_TEACHER = "eve@test.com";

    /** Texts that only people of the course (or approved teachers) may see. */
    static final List<String> SECRETS = List.of("https://example.com/secret-video", "https://example.com/secret-slides",
            "https://example.com/secret-meeting", "Secret draft", "boris@test.com", "Secret request of Boris",
            "Secret answer of Boris");

    static final Map<String, String> PARAMS = new LinkedHashMap<>();
    static {
        String longText = "A text that is long enough for every form of the application. ".repeat(3).trim();
        for (String name : List.of("message", "response", "reviewText", "description", "content")) {
            PARAMS.put(name, longText);
        }
        PARAMS.putAll(Map.of("title", "Taken over", "topic", "Programming", "name", "Taken over", "text", "Taken over?",
                "comment", "Taken over", "videoUrl", "https://example.com/v", "url", "https://example.com/r"));
        PARAMS.putAll(Map.of("direction", "up", "grade", "50", "points", "1", "correctOption", "0", "type", "MCQ",
                "minimumGrade", "1", "rating", "5", "assistant", "true", "status", "RESOLVED"));
        PARAMS.putAll(Map.of("email", "new@test.com", "password", "Passw0rd!x", "firstName", "Taken", "lastName", "Over",
                "role", "STUDENT", "friendEmail", "friend@test.com", "q", "a", "query", "a"));
        PARAMS.putAll(Map.of("dayOfWeek", "MONDAY", "day", "MONDAY", "startTime", "10:00", "endTime", "11:00"));
        PARAMS.putAll(Map.of("currentPassword", "wrong", "newPassword", "Passw0rd!x", "confirmPassword", "Passw0rd!x"));
    }

    @Autowired MockMvc mockMvc;
    @Autowired EntityManager em;
    @Autowired UserDetailsService userDetailsService;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mapping;

    record Route(HttpMethod method, String pattern) {
        @Override
        public String toString() {
            return method + " " + pattern;
        }
    }

    record Answer(int status, String redirect, boolean refused, TreeSet<String> secrets) {
    }

    // --- the test ---------------------------------------------------------------------

    @Test
    void aTeacherWaitingForApproval_shouldGetNoFurtherThanAStudent_onAnyRoute() {
        List<Route> routes = routes();
        assertThat(routes).as("routes found").hasSizeGreaterThan(80);
        List<String> problems = new ArrayList<>();
        for (Route route : routes) {
            for (String status : List.of("PUBLISHED", "DRAFT")) {
                Answer student = call(route, status, STUDENT);
                Answer pending = call(route, status, PENDING);
                if (student.refused() && !pending.refused()) {
                    problems.add(route + " (" + status + "): a student is refused, the teacher gets " + pending);
                }
                if (!student.secrets().containsAll(pending.secrets())) {
                    problems.add(route + " (" + status + "): shows the teacher " + pending.secrets());
                }
                if (pending.status() == 400) {
                    problems.add(route + " (" + status + "): answers 400, so access is not tested; add its parameters");
                }
            }
        }
        assertThat(problems).isEmpty();
    }

    @Test
    void approvedTeachersAndEnrolledStudents_shouldKeepTheirAccess() {
        for (String path : List.of("/api/lectures", "/api/lectures/{id}", "/api/users", "/api/users/{id}",
                "/api/users/email/{email}")) {
            Answer answer = call(new Route(HttpMethod.GET, path), "PUBLISHED", OTHER_TEACHER);
            assertThat(answer.status()).as(path).isEqualTo(200);
            assertThat(answer.secrets()).as(path).isNotEmpty();
        }
        Route comment = new Route(HttpMethod.POST, "/courses/{courseId}/lectures/{lectureId}/comments");
        assertThat(call(comment, "PUBLISHED", OTHER_TEACHER).refused()).isFalse();
        assertThat(call(comment, "PUBLISHED", "boris@test.com").refused()).isFalse();
    }

    /** A rule for GET does not cover HEAD, which Spring sends to the same handler. */
    @Test
    void aStudent_shouldBeRefusedTheHeadRequest_whereverTheGetIsRefused() {
        for (Route route : routes()) {
            if (route.method() == HttpMethod.GET && call(route, "PUBLISHED", STUDENT).refused()) {
                assertThat(call(new Route(HttpMethod.HEAD, route.pattern()), "PUBLISHED", STUDENT).refused())
                        .as("HEAD " + route.pattern()).isTrue();
            }
        }
    }

    // --- calling a route ----------------------------------------------------------------

    /** Every method and path of our own controllers. */
    List<Route> routes() {
        List<Route> routes = new ArrayList<>();
        mapping.getHandlerMethods().forEach((info, handler) -> {
            if (handler.getBeanType().getPackageName().startsWith(getClass().getPackageName())) {
                for (RequestMethod method : info.getMethodsCondition().getMethods()) {
                    info.getPatternValues().forEach(p -> routes.add(new Route(method.asHttpMethod(), p)));
                }
            }
        });
        routes.sort(java.util.Comparator.comparing(Route::pattern).thenComparing(r -> r.method().name()));
        return routes;
    }

    /** Creates the data, sends the request and rolls everything back. */
    Answer call(Route route, String courseStatus, String email) {
        return new TransactionTemplate(transactionManager).execute(tx -> {
            tx.setRollbackOnly();
            try {
                Map<String, Object> ids = createData(courseStatus);
                em.flush();
                em.clear();
                return send(route, ids, email);
            } catch (Exception e) {
                throw new IllegalStateException(route + " as " + email, e);
            }
        });
    }

    private Answer send(Route route, Map<String, Object> ids, String email) throws Exception {
        String url = route.pattern().replaceAll("\\{(\\w+):[^}]*}", "{$1}");
        ids.put("id", url.startsWith("/api/lectures") ? ids.get("lectureId")
                : url.contains("/users") ? ids.get("studentId") : ids.get("courseId"));
        for (Map.Entry<String, Object> id : ids.entrySet()) {
            url = url.replace("{" + id.getKey() + "}", id.getValue().toString());
        }
        assertThat(url).as("path variable without a value").doesNotContain("{");

        boolean api = url.startsWith("/api/");
        boolean read = route.method() == HttpMethod.GET || route.method() == HttpMethod.HEAD;
        MockHttpServletRequestBuilder request;
        if (route.method() == HttpMethod.POST && url.endsWith("/assignments")) {
            request = multipart(url).file(new MockMultipartFile("file", "work.txt", "text/plain", new byte[]{1}));
        } else {
            request = request(route.method(), url);
        }
        if (api && !read) {
            request.contentType(MediaType.APPLICATION_JSON).content("""
                    {"title":"Taken over","topic":"x","description":"d","videoUrl":"https://example.com/v",
                     "email":"new@test.com","password":"Passw0rd!x","firstName":"A","lastName":"B","role":"STUDENT",
                     "course":{"courseId":%s,"title":"x","topic":"x","description":"d"}}"""
                    .formatted(ids.get("courseId")).replaceAll(
                            url.contains("/lectures") ? "\"(topic|email|password|firstName|lastName|role)\":\"[^\"]*\",(?=\\s*\")"
                                    : url.contains("/courses") ? ",\\s*\"course\":\\{[^}]*}" : "$^", ""));
        } else {
            if (!url.startsWith("/api/users")) {   // there they would filter the list
                PARAMS.forEach(request::param);
            }
            request.param("option", "a", "b").param("assigneeId", ids.get("studentId").toString())
                    .param("prerequisiteCourseId", ids.get("prerequisiteCourseId").toString())
                    .param("question_" + ids.get("questionId"), "0")
                    .param("points_" + ids.get("answerId"), "1");
        }
        if (email != null) {
            request.with(user(userDetailsService.loadUserByUsername(email)));
        }
        MvcResult result = mockMvc.perform(request.with(csrf())).andReturn();
        MockHttpServletResponse response = result.getResponse();
        String redirect = response.getRedirectedUrl();
        boolean refused = response.getStatus() >= 400 || (result.getFlashMap() != null && result.getFlashMap().containsKey("error"))
                || (redirect != null && redirect.endsWith("/login") && !url.equals("/register"));
        TreeSet<String> secrets = new TreeSet<>();
        String body = response.getContentAsString().replace(url, "");   // error answers repeat the address asked for
        SECRETS.stream().filter(body::contains).forEach(secrets::add);
        return new Answer(response.getStatus(), redirect, refused, secrets);
    }

    // --- data ---------------------------------------------------------------------------

    private Map<String, Object> createData(String courseStatus) {
        User tina = person("tina", UserRole.TEACHER, true);
        person("eve", UserRole.TEACHER, true);
        person("pending", UserRole.TEACHER, false);
        person("sam", UserRole.STUDENT, true);
        User boris = person("boris", UserRole.STUDENT, true);
        Course course = course("PUBLISHED".equals(courseStatus) ? "Java" : "Secret draft", courseStatus, tina);
        Course prerequisite = course("Basics", "PUBLISHED", tina);

        Lecture lecture = new Lecture();
        lecture.setCourse(course);
        lecture.setTitle("Intro");
        lecture.setDescription("d");
        lecture.setVideoUrl("https://example.com/secret-video");
        lecture.setLive(true);
        lecture.setLiveStart(LocalDateTime.now().minusDays(1));
        lecture.setMeetingUrl("https://example.com/secret-meeting");
        lecture.setLectureOrder(1);
        em.persist(lecture);

        CourseGroup group = new CourseGroup();
        group.setCourse(course);
        group.setName("Group A");
        em.persist(group);
        Enrollment enrollment = new Enrollment();
        enrollment.setStudent(boris);
        enrollment.setCourse(course);
        enrollment.setCourseGroup(group);
        em.persist(enrollment);

        CourseResource resource = new CourseResource();
        resource.setCourse(course);
        resource.setTitle("Slides");
        resource.setUrl("https://example.com/secret-slides");
        resource.setCreatedAt(LocalDateTime.now());
        em.persist(resource);
        ResourceRequest resourceRequest = new ResourceRequest();
        resourceRequest.setCourse(course);
        resourceRequest.setStudent(boris);
        resourceRequest.setMessage("Secret request of Boris");
        resourceRequest.setStatus(ResourceRequest.STATUS_OPEN);
        resourceRequest.setCreatedAt(LocalDateTime.now());
        em.persist(resourceRequest);
        Assignment assignment = new Assignment();
        assignment.setStudent(boris);
        assignment.setLecture(lecture);
        assignment.setSubmissionFilePath("pom.xml");   // a file that exists
        assignment.setSubmittedAt(LocalDateTime.now());
        em.persist(assignment);

        CoursePrerequisite link = new CoursePrerequisite();
        link.setCourse(course);
        link.setPrerequisiteCourse(prerequisite);
        em.persist(link);

        Exam exam = new Exam();
        exam.setCourse(course);
        exam.setActive(true);
        OpenQuestion question = new OpenQuestion();
        question.setExam(exam);
        question.setText("Why?");
        exam.getQuestions().add(question);
        em.persist(exam);
        ExamAttempt attempt = new ExamAttempt();
        attempt.setExam(exam);
        attempt.setStudent(boris);
        attempt.setSubmittedAt(LocalDateTime.now());
        ExamAnswer answer = new ExamAnswer();
        answer.setAttempt(attempt);
        answer.setQuestion(question);
        answer.setText("Secret answer of Boris");
        attempt.getAnswers().add(answer);
        em.persist(attempt);

        TutoringSlot slot = new TutoringSlot();
        slot.setTeacher(tina);
        slot.setDayOfWeek(java.time.DayOfWeek.FRIDAY);
        slot.setStartTime(java.time.LocalTime.of(9, 0));
        slot.setEndTime(java.time.LocalTime.of(10, 0));
        em.persist(slot);

        Map<String, Object> ids = new LinkedHashMap<>();
        ids.put("courseId", course.getCourseId());
        ids.put("lectureId", lecture.getLectureId());
        ids.put("studentId", boris.getUserId());
        ids.put("teacherId", tina.getUserId());
        ids.put("groupId", group.getGroupId());
        ids.put("resourceId", resource.getResourceId());
        ids.put("requestId", resourceRequest.getRequestId());
        ids.put("assignmentId", assignment.getAssignmentId());
        ids.put("prerequisiteCourseId", prerequisite.getCourseId());
        ids.put("questionId", question.getQuestionId());
        ids.put("attemptId", attempt.getAttemptId());
        ids.put("answerId", answer.getAnswerId());
        ids.put("slotId", slot.getSlotId());
        ids.put("email", boris.getEmail());
        return ids;
    }

    private User person(String name, UserRole role, boolean approved) {
        User person = new User();
        person.setEmail(name + "@test.com");
        person.setPassword("{noop}x");
        person.setFirstName(name);
        person.setLastName("Test");
        person.setRole(role);
        person.setStatus("ACTIVE");
        person.setTeacherApproved(approved);
        person.setEmailVerified(true);   // a verified address is not enough either
        em.persist(person);
        return person;
    }

    private Course course(String title, String status, User teacher) {
        Course course = new Course();
        course.setTitle(title);
        course.setTopic("Programming");
        course.setDescription("d");
        course.setStatus(status);
        course.setAttendanceRequired(true);
        course.setTeacher(teacher);
        em.persist(course);
        return course;
    }
}
