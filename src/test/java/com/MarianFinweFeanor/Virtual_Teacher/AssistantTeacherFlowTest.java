package com.MarianFinweFeanor.Virtual_Teacher;

import com.MarianFinweFeanor.Virtual_Teacher.Model.*;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.*;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.EnrollmentService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * SCRUM-37: what an assistant teacher can and cannot do, with security, services and an
 * in-memory database. Anna is an assistant of Tina's course Java, where Boris is a plain
 * student; Anna is also a plain student of Tina's course Python.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:assistants;DB_CLOSE_DELAY=-1")
@Transactional
class AssistantTeacherFlowTest {

    private static final String VIDEO = "https://example.com/video";

    @Autowired private MockMvc mockMvc;
    @Autowired private EntityManager em;
    @Autowired private EnrollmentService enrollmentService;
    @Autowired private EnrollmentRepository enrollmentRepository;
    @Autowired private LectureRepository lectureRepository;
    @Autowired private CourseResourceRepository resourceRepository;

    private User anna;
    private User boris;
    private Course java;
    private Course python;
    private Lecture first;
    private Lecture second;
    private Lecture pythonLecture;
    private Assignment borisWork;
    private ResourceRequest borisRequest;
    private CourseResource resource;

    @BeforeEach
    void setUp() {
        User tina = person("Tina", UserRole.TEACHER);
        person("Eve", UserRole.TEACHER);
        anna = person("Anna", UserRole.STUDENT);
        boris = person("Boris", UserRole.STUDENT);
        java = course("Java", tina);
        python = course("Python", tina);
        first = lecture(java, "Intro", 1);
        first.setAssignmentRequired(true);
        second = lecture(java, "Loops", 2);
        pythonLecture = lecture(python, "Basics", 1);
        enroll(anna, java).setAssistant(true);
        enroll(boris, java);
        enroll(anna, python);

        borisWork = new Assignment();
        borisWork.setStudent(boris);
        borisWork.setLecture(first);
        borisWork.setSubmissionFilePath("uploads/boris-work.txt");
        borisWork.setSubmittedAt(LocalDateTime.now());
        em.persist(borisWork);
        borisRequest = new ResourceRequest();
        borisRequest.setCourse(java);
        borisRequest.setStudent(boris);
        borisRequest.setMessage("Something private Boris asked for");
        borisRequest.setStatus(ResourceRequest.STATUS_OPEN);
        borisRequest.setCreatedAt(LocalDateTime.now());
        em.persist(borisRequest);
        resource = new CourseResource();
        resource.setCourse(java);
        resource.setTitle("Slides");
        resource.setUrl("https://example.com/slides");
        resource.setCreatedAt(LocalDateTime.now());
        em.persist(resource);
        flushAndClear();
    }

    private User person(String name, UserRole role) {
        User user = new User();
        user.setEmail(name.toLowerCase() + "@test.com");
        user.setPassword("{noop}x");
        user.setFirstName(name);
        user.setLastName("Test");
        user.setRole(role);
        user.setStatus("ACTIVE");
        user.setTeacherApproved(role == UserRole.TEACHER);
        user.setEmailVerified(true);
        em.persist(user);
        return user;
    }

    private Course course(String title, User teacher) {
        Course course = new Course();
        course.setTitle(title);
        course.setTopic("Programming");
        course.setDescription("About " + title);
        course.setStatus("PUBLISHED");
        course.setAttendanceRequired(true);
        course.setTeacher(teacher);
        em.persist(course);
        return course;
    }

    private Lecture lecture(Course course, String title, int order) {
        Lecture lecture = new Lecture();
        lecture.setCourse(course);
        lecture.setTitle(title);
        lecture.setDescription("d");
        lecture.setVideoUrl(VIDEO);
        lecture.setLectureOrder(order);
        em.persist(lecture);
        return lecture;
    }

    private Enrollment enroll(User student, Course course) {
        Enrollment enrollment = new Enrollment();
        enrollment.setStudent(student);
        enrollment.setCourse(course);
        em.persist(enrollment);
        return enrollment;
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    private static RequestPostProcessor as(String name) {
        String role = switch (name) {
            case "tina", "eve" -> "TEACHER";
            case "ada" -> "ADMIN";
            default -> "STUDENT";
        };
        return user(name + "@test.com").roles(role);
    }

    private ResultActions send(String name, MockHttpServletRequestBuilder request) throws Exception {
        ResultActions result = mockMvc.perform(request.with(as(name)).with(csrf()));
        flushAndClear();
        return result;
    }

    private String url(Course course, String path) {
        return "/courses/" + course.getCourseId() + path;
    }

    private String url(Lecture lecture, String path) {
        return url(lecture.getCourse(), "/lectures/" + lecture.getLectureId() + path);
    }

    private static MockHttpServletRequestBuilder lectureForm(String url, String title) {
        return post(url).param("title", title).param("description", "d").param("videoUrl", VIDEO);
    }

    private Lecture stored(Lecture lecture) {
        return lectureRepository.findById(lecture.getLectureId()).orElseThrow();
    }

    private Enrollment enrolmentOf(User student, Course course) {
        return enrollmentRepository.findByStudent_UserIdAndCourse_CourseId(student.getUserId(), course.getCourseId())
                .orElseThrow();
    }

    private List<String> titles(Course course) {
        return lectureRepository.findAllByCourse_CourseIdOrderByLectureOrderAscLectureIdAsc(course.getCourseId())
                .stream().map(Lecture::getTitle).toList();
    }

    /** 403 from the URL rules, or the redirect the MVC handler gives for AccessDeniedException. */
    private void assertRefused(String name, MockHttpServletRequestBuilder request, String what) throws Exception {
        MvcResult result = send(name, request).andReturn();
        boolean refused = result.getResponse().getStatus() == 403
                || ("/courses".equals(result.getResponse().getRedirectedUrl())
                        && "You do not have access".equals(result.getFlashMap().get("error")));
        assertThat(refused).as("%s: %s answered %s %s", name, what, result.getResponse().getStatus(),
                result.getResponse().getRedirectedUrl()).isTrue();
    }

    // --- what an assistant can do ---------------------------------------------------

    @Test
    void anAssistant_shouldAddEditAndReorderLectures() throws Exception {
        send("anna", get(url(java, "/lectures/add-lecture"))).andExpect(status().isOk());
        send("anna", lectureForm(url(java, "/lectures/add-lecture"), "Streams"))
                .andExpect(redirectedUrl(url(java, "/lectures")));
        assertThat(titles(java)).containsExactly("Intro", "Loops", "Streams");

        send("anna", get(url(second, "/edit"))).andExpect(status().isOk());
        send("anna", lectureForm(url(second, "/edit"), "Loops and lists"))
                .andExpect(redirectedUrl(url(second, "")));
        send("anna", post(url(second, "/move")).param("direction", "up"))
                .andExpect(redirectedUrl(url(java, "/lectures")));
        assertThat(titles(java)).containsExactly("Loops and lists", "Intro", "Streams");
    }

    @Test
    void anAssistant_shouldManageTheResources() throws Exception {
        send("anna", post(url(java, "/resources")).param("title", "Book").param("url", "https://example.com/book"))
                .andExpect(flash().attribute("msg", "Resource added."));
        send("anna", post(url(java, "/resources/" + resource.getResourceId() + "/delete")))
                .andExpect(flash().attribute("msg", "Resource removed."));
        assertThat(resourceRepository.findAll()).extracting(CourseResource::getTitle).containsExactly("Book");
    }

    @Test
    void thePages_shouldOfferAnAssistantTheContentButtons_only() throws Exception {
        send("anna", get(url(java, "")))
                .andExpect(content().string(containsString("assistant-note")))
                .andExpect(content().string(containsString("/lectures/add-lecture")))
                .andExpect(content().string(containsString("add-resource-form")))
                .andExpect(content().string(containsString("/resources/" + resource.getResourceId() + "/delete")))
                .andExpect(content().string(not(containsString("course-groups-link"))))
                .andExpect(content().string(not(containsString("course-progress-link"))))
                .andExpect(content().string(not(containsString("manage-exam-link"))))
                .andExpect(content().string(not(containsString(url(java, "/students")))))
                .andExpect(content().string(not(containsString(url(java, "/edit")))))
                .andExpect(content().string(not(containsString("add-prerequisite-form"))))
                .andExpect(content().string(not(containsString("Something private Boris"))));
        send("anna", get(url(java, "/lectures")))
                .andExpect(content().string(containsString("/lectures/add-lecture")))
                .andExpect(content().string(containsString(url(second, "/edit"))))
                .andExpect(content().string(containsString(url(second, "/move"))));

        em.find(Lecture.class, first.getLectureId()).setLive(true);
        em.find(Lecture.class, first.getLectureId()).setLiveStart(LocalDateTime.now().minusDays(1));
        flushAndClear();
        send("anna", get(url(first, "")))
                .andExpect(content().string(containsString(url(first, "/edit"))))
                .andExpect(content().string(not(containsString("lecture-attendance-link"))))
                .andExpect(content().string(not(containsString("Grade submissions"))));
        send("tina", get(url(first, "")))
                .andExpect(content().string(containsString("lecture-attendance-link")))
                .andExpect(content().string(containsString("Grade submissions")));
    }

    // --- what an assistant cannot do --------------------------------------------------

    @Test
    void anAssistant_shouldBeRefusedEverythingElseATeacherDoes() throws Exception {
        String work = "/assignments/" + borisWork.getAssignmentId();
        String request = "/resource-requests/" + borisRequest.getRequestId();
        Map<String, MockHttpServletRequestBuilder> teacherOnly = new LinkedHashMap<>();
        teacherOnly.put("course form", get(url(java, "/edit")));
        teacherOnly.put("save course", post(url(java, "/edit")).param("title", "Mine").param("topic", "x"));
        teacherOnly.put("new course form", get("/courses/add"));
        teacherOnly.put("new course", post("/courses/add").param("title", "Mine").param("topic", "x"));
        teacherOnly.put("publish", post(url(java, "/publish")));
        teacherOnly.put("student list", get(url(java, "/students")));
        teacherOnly.put("student search", get("/students"));
        teacherOnly.put("choose assistants", post(url(java, "/students/" + boris.getUserId() + "/assistant"))
                .param("assistant", "true"));
        teacherOnly.put("progress", get(url(java, "/progress")));
        teacherOnly.put("groups", get(url(java, "/groups")));
        teacherOnly.put("new group", post(url(java, "/groups")).param("name", "A"));
        teacherOnly.put("assign groups", post(url(java, "/groups/members")));
        teacherOnly.put("exam", get(url(java, "/exam/manage")));
        teacherOnly.put("exam settings", post(url(java, "/exam/manage")).param("minimumGrade", "1"));
        teacherOnly.put("exam question", post(url(java, "/exam/manage/questions")).param("text", "?"));
        teacherOnly.put("exam grading", get(url(java, "/exam/manage/grading")));
        teacherOnly.put("attendance", get(url(first, "/attendance")));
        teacherOnly.put("save attendance", post(url(first, "/attendance")));
        teacherOnly.put("grade", post(url(first, work + "/grade")).param("grade", "100"));
        teacherOnly.put("download other work", get(url(first, work + "/download")));
        teacherOnly.put("prerequisite", post(url(java, "/prerequisites"))
                .param("prerequisiteCourseId", python.getCourseId().toString()));
        teacherOnly.put("remove prerequisite", post(url(java, "/prerequisites/" + python.getCourseId() + "/delete")));
        teacherOnly.put("request status", post(url(java, request + "/status")).param("status", "RESOLVED"));
        teacherOnly.put("assign request", post(url(java, request + "/assign"))
                .param("assigneeId", anna.getUserId().toString()));
        teacherOnly.put("API: delete lecture", delete("/api/lectures/" + second.getLectureId()));
        teacherOnly.put("API: save lecture", put("/api/lectures/" + second.getLectureId())
                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"x\",\"videoUrl\":\"" + VIDEO + "\"}"));
        teacherOnly.put("API: delete course", delete("/api/courses/" + java.getCourseId()));
        teacherOnly.put("API: students", get("/api/courses/" + java.getCourseId() + "/students"));
        teacherOnly.put("API: users", get("/api/users"));

        for (Map.Entry<String, MockHttpServletRequestBuilder> entry : teacherOnly.entrySet()) {
            assertRefused("anna", entry.getValue(), entry.getKey());
        }

        assertThat(titles(java)).containsExactly("Intro", "Loops");
        assertThat(em.find(Course.class, java.getCourseId()).getTitle()).isEqualTo("Java");
        assertThat(em.find(Assignment.class, borisWork.getAssignmentId()).getGrade()).isNull();
        assertThat(em.find(ResourceRequest.class, borisRequest.getRequestId()).getStatus())
                .isEqualTo(ResourceRequest.STATUS_OPEN);
        assertThat(enrolmentOf(boris, java).isAssistant()).isFalse();
    }

    @Test
    void anAssistant_shouldNotSeeOtherStudentsSubmissions() throws Exception {
        send("anna", get(url(first, "/assignments")))
                .andExpect(content().string(not(containsString("boris"))))
                .andExpect(content().string(not(containsString("/assignments/" + borisWork.getAssignmentId()))));
    }

    /** Otherwise an assistant could switch the assignments off and collect the certificate without a grade. */
    @Test
    void anAssistant_shouldNotChangeWhetherALectureHasAnAssignment() throws Exception {
        for (Lecture lecture : new Lecture[]{first, second}) {
            LectureProgress progress = new LectureProgress();
            progress.setLecture(em.find(Lecture.class, lecture.getLectureId()));
            progress.setStudent(em.find(User.class, anna.getUserId()));
            progress.setFinishedAt(LocalDateTime.now());
            em.persist(progress);
        }
        flushAndClear();
        send("anna", get(url(first, "/edit"))).andExpect(content().string(containsString("assignment-teacher-only")));

        send("anna", lectureForm(url(first, "/edit"), "Intro 2"));   // the box is not ticked
        assertThat(stored(first).getTitle()).isEqualTo("Intro 2");
        assertThat(stored(first).isAssignmentRequired()).isTrue();
        assertThat(enrolmentOf(anna, java).getCompletionStatus()).isEqualTo(Enrollment.CompletionStatus.IN_PROGRESS);
        send("anna", lectureForm(url(second, "/edit"), "Loops").param("assignmentRequired", "true"));
        assertThat(stored(second).isAssignmentRequired()).isFalse();

        send("tina", get(url(first, "/edit")))
                .andExpect(content().string(not(containsString("assignment-teacher-only"))));
        send("tina", lectureForm(url(first, "/edit"), "Intro 3"));
        assertThat(stored(first).isAssignmentRequired()).isFalse();
        assertThat(enrolmentOf(anna, java).getCompletionStatus()).isEqualTo(Enrollment.CompletionStatus.COMPLETED);
    }

    /** Teachers click the video link, so it must not run a script. */
    @Test
    void anAssistant_shouldOnlySaveWebLinksAsVideo() throws Exception {
        for (String link : new String[]{"javascript:alert(1)", " JavaScript:alert(1)", "data:text/html,x", "video.mp4"}) {
            for (String form : new String[]{url(java, "/lectures/add-lecture"), url(second, "/edit")}) {
                send("anna", post(form).param("title", "Changed").param("description", "d").param("videoUrl", link))
                        .andExpect(status().isOk())
                        .andExpect(content().string(containsString("must start with http:// or https://")));
            }
        }
        assertThat(titles(java)).containsExactly("Intro", "Loops");
        assertThat(stored(second).getVideoUrl()).isEqualTo(VIDEO);

        em.find(Lecture.class, second.getLectureId()).setVideoUrl("/videos/loops.mp4");   // set by the teacher
        flushAndClear();
        send("anna", post(url(second, "/edit")).param("title", "Loops 2").param("description", "d")
                .param("videoUrl", "/videos/loops.mp4"));
        assertThat(stored(second).getTitle()).isEqualTo("Loops 2");
    }

    // --- who is an assistant ----------------------------------------------------------

    private void assertCannotEditContent(String name, Course course, Lecture lecture) throws Exception {
        long lectures = lectureRepository.count();
        assertRefused(name, get(url(course, "/lectures/add-lecture")), "add form");
        assertRefused(name, lectureForm(url(course, "/lectures/add-lecture"), "Mine"), "add lecture");
        assertRefused(name, get(url(lecture, "/edit")), "edit form");
        assertRefused(name, lectureForm(url(lecture, "/edit"), "Mine"), "edit lecture");
        assertRefused(name, post(url(lecture, "/move")).param("direction", "down"), "move lecture");
        assertRefused(name, post(url(course, "/resources")).param("title", "x").param("url", VIDEO), "add resource");
        if (course == java) {
            assertRefused(name, post(url(java, "/resources/" + resource.getResourceId() + "/delete")), "remove resource");
        }
        assertThat(lectureRepository.count()).isEqualTo(lectures);
        assertThat(lectureRepository.findAll()).extracting(Lecture::getTitle).doesNotContain("Mine");
        assertThat(resourceRepository.count()).isEqualTo(1);
    }

    @Test
    void onlyAssistantsOfThisCourse_shouldEditItsContent() throws Exception {
        assertCannotEditContent("boris", java, first);            // enrolled, not an assistant
        assertCannotEditContent("anna", python, pythonLecture);   // an assistant, but of the other course
        assertCannotEditContent("eve", java, first);              // a teacher of other courses
        send("boris", get(url(java, "")))
                .andExpect(content().string(not(containsString("assistant-note"))))
                .andExpect(content().string(not(containsString("add-resource-form"))))
                .andExpect(content().string(not(containsString("/lectures/add-lecture"))));
        // a lecture of another course through the assistant's own course
        send("anna", lectureForm(url(java, "/lectures/" + pythonLecture.getLectureId() + "/edit"), "Mine"));
        send("anna", post(url(java, "/lectures/" + pythonLecture.getLectureId() + "/move")).param("direction", "up"))
                .andExpect(status().isNotFound());
        assertThat(stored(pythonLecture).getTitle()).isEqualTo("Basics");
    }

    @Test
    void theTeacher_shouldAddAndRemoveAnAssistant() throws Exception {
        String assistant = url(java, "/students/" + boris.getUserId() + "/assistant");
        send("tina", get(url(java, "/students")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Make assistant")))
                .andExpect(content().string(containsString("Remove")));

        send("tina", post(assistant).param("assistant", "true"))
                .andExpect(redirectedUrl(url(java, "/students")))
                .andExpect(flash().attribute("msg", "Assistant teacher added."));
        send("boris", get(url(java, "/lectures/add-lecture"))).andExpect(status().isOk());
        assertThat(enrollmentService.getAssistantIds(java.getCourseId()))
                .containsExactlyInAnyOrder(anna.getUserId(), boris.getUserId());

        send("tina", post(assistant).param("assistant", "false"))
                .andExpect(flash().attribute("msg", "Assistant teacher removed."));
        assertCannotEditContent("boris", java, first);
    }

    @Test
    void anAdmin_shouldChooseAssistants_butAnotherTeacherNot() throws Exception {
        person("Ada", UserRole.ADMIN);
        flushAndClear();
        String assistant = url(java, "/students/" + boris.getUserId() + "/assistant");
        assertRefused("eve", post(assistant).param("assistant", "true"), "choose assistants");
        assertThat(enrolmentOf(boris, java).isAssistant()).isFalse();
        send("ada", post(assistant).param("assistant", "true"));
        assertThat(enrolmentOf(boris, java).isAssistant()).isTrue();
    }

    @Test
    void onlyEnrolledStudents_shouldBecomeAssistants() throws Exception {
        send("tina", post(url(python, "/students/" + boris.getUserId() + "/assistant")).param("assistant", "true"))
                .andExpect(redirectedUrl(url(python, "/students")))
                .andExpect(flash().attribute("error", containsString("no longer enrolled")));

        User eve = em.createQuery("select u from User u where u.firstName = 'Eve'", User.class).getSingleResult();
        enroll(eve, java);
        flushAndClear();
        send("tina", post(url(java, "/students/" + eve.getUserId() + "/assistant")).param("assistant", "true"))
                .andExpect(flash().attribute("error", containsString("Only a student")));
        assertThat(enrolmentOf(eve, java).isAssistant()).isFalse();
    }

    @Test
    void unenrolling_shouldEndIt_alsoAfterEnrollingAgain() throws Exception {
        send("anna", post(url(java, "/unenroll")));
        assertCannotEditContent("anna", java, first);
        send("anna", post(url(java, "/enroll")));
        assertThat(enrolmentOf(anna, java).isAssistant()).isFalse();
        assertCannotEditContent("anna", java, first);
    }

    @Test
    void anAssistant_shouldNotEditACourseThatIsADraftAgain() throws Exception {
        em.find(Course.class, java.getCourseId()).setStatus("DRAFT");
        flushAndClear();
        assertCannotEditContent("anna", java, first);
    }
}
