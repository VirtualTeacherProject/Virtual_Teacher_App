package com.MarianFinweFeanor.Virtual_Teacher;

import com.MarianFinweFeanor.Virtual_Teacher.Controller.RestController.CourseRestController;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Course;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseAccessService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * SCRUM-22: the course REST API must not expose drafts to users who cannot see them.
 */
@ActiveProfiles("test")
@WebMvcTest(CourseRestController.class)
class CourseRestControllerTest {

    private static final String STUDENT = "student@test.com";
    private static final String TEACHER = "teacher@test.com";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private CourseService courseService;

    @MockBean
    private CourseAccessService courseAccessService;

    @MockBean
    private com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.UserService userService;   // issue 11

    @MockBean
    private com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.EnrollmentService enrollmentService;   // issue 18

    @MockBean
    private UserRepository userRepository;   // needed by GlobalModelAttributes / CustomUserDetailsService

    private static Course course(long id, String title, String status) {
        Course course = new Course();
        course.setCourseId(id);
        course.setTitle(title);
        course.setStatus(status);
        return course;
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void getAllCourses_shouldReturnOnlyVisibleCourses_forStudent() throws Exception {
        given(courseAccessService.canManageCourses(STUDENT)).willReturn(false);
        given(courseService.getVisibleCourses(STUDENT, false))
                .willReturn(List.of(course(1L, "Published", "PUBLISHED")));

        mockMvc.perform(get("/api/courses").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("PUBLISHED"));

        verify(courseService, never()).getAllCourses();
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void getAllCourses_shouldIncludeOwnDrafts_forCourseManager() throws Exception {
        given(courseAccessService.canManageCourses(TEACHER)).willReturn(true);
        given(courseService.getVisibleCourses(TEACHER, true)).willReturn(List.of(
                course(1L, "Published", "PUBLISHED"),
                course(2L, "My draft", "DRAFT")));

        mockMvc.perform(get("/api/courses").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        verify(courseService, never()).getAllCourses();
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void getCourseById_shouldReturn404_forDraftTheUserCannotView() throws Exception {
        Course draft = course(2L, "Draft", "DRAFT");
        given(courseService.getCourseById(2L)).willReturn(Optional.of(draft));
        given(courseAccessService.canViewCourse(draft, STUDENT)).willReturn(false);

        mockMvc.perform(get("/api/courses/{id}", 2).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void getCourseById_shouldReturnCourse_whenUserCanView() throws Exception {
        Course published = course(1L, "Published", "PUBLISHED");
        given(courseService.getCourseById(1L)).willReturn(Optional.of(published));
        given(courseAccessService.canViewCourse(published, STUDENT)).willReturn(true);

        mockMvc.perform(get("/api/courses/{id}", 1).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.courseId").value(1))
                .andExpect(jsonPath("$.title").value("Published"));
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void getCourseById_shouldReturnDraft_forCourseManager() throws Exception {
        Course draft = course(2L, "Draft", "DRAFT");
        given(courseService.getCourseById(2L)).willReturn(Optional.of(draft));
        given(courseAccessService.canViewCourse(draft, TEACHER)).willReturn(true);

        mockMvc.perform(get("/api/courses/{id}", 2).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void getCourseById_shouldReturn404_whenCourseDoesNotExist() throws Exception {
        given(courseService.getCourseById(99L)).willReturn(Optional.empty());

        mockMvc.perform(get("/api/courses/{id}", 99).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());
    }

    // --- SCRUM-52: only the course's own teacher or an admin changes a course -----

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void updateCourse_shouldAnswer403_forATeacherOfAnotherCourse() throws Exception {
        Course course = course(1L, "Java", "PUBLISHED");
        given(courseService.getCourseById(1L)).willReturn(Optional.of(course));
        doThrow(new org.springframework.security.access.AccessDeniedException("not yours"))
                .when(courseAccessService).ensureCanManageCourse(course, TEACHER);

        mockMvc.perform(put("/api/courses/{id}", 1).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Taken over\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("not yours"));

        verify(courseService, never()).updateCourse(anyLong(), any());
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void deleteCourse_shouldAnswer403_forATeacherOfAnotherCourse() throws Exception {
        Course course = course(1L, "Java", "PUBLISHED");
        given(courseService.getCourseById(1L)).willReturn(Optional.of(course));
        doThrow(new org.springframework.security.access.AccessDeniedException("not yours"))
                .when(courseAccessService).ensureCanManageCourse(course, TEACHER);

        mockMvc.perform(delete("/api/courses/{id}", 1).with(csrf())).andExpect(status().isForbidden());

        verify(courseService, never()).deleteCourse(anyLong());
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void deleteCourse_shouldWork_forTheCoursesTeacher() throws Exception {
        given(courseService.getCourseById(1L)).willReturn(Optional.of(course(1L, "Java", "PUBLISHED")));

        mockMvc.perform(delete("/api/courses/{id}", 1).with(csrf())).andExpect(status().isNoContent());

        verify(courseService).deleteCourse(1L);
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void updateCourse_shouldAnswer404_forMissingCourse() throws Exception {
        given(courseService.getCourseById(9L)).willReturn(Optional.empty());

        mockMvc.perform(put("/api/courses/{id}", 9).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
    }

    // --- issue 11 (found in SCRUM-52): POST creates a course owned by the caller ---

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void createCourse_shouldCreateTheCourseAsTheCaller() throws Exception {
        Course saved = course(5L, "Mine", "DRAFT");
        given(courseService.createCourseAs(any(Course.class), org.mockito.ArgumentMatchers.eq(TEACHER)))
                .willReturn(saved);

        mockMvc.perform(post("/api/courses").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Mine\",\"teacher\":{\"userId\":99}}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.courseId").value(5));

        verify(userService).ensureApprovedTeacher(TEACHER);
        verify(courseService, never()).createCourse(any());
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void createCourse_shouldAnswer403_forTeacherAwaitingApproval() throws Exception {
        doThrow(new org.springframework.security.access.AccessDeniedException("pending approval"))
                .when(userService).ensureApprovedTeacher(TEACHER);

        mockMvc.perform(post("/api/courses").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Mine\"}"))
                .andExpect(status().isForbidden());

        verify(courseService, never()).createCourseAs(any(), any());
    }

    // --- Audit issue 17: course JSON must not follow students -> courses -> students ---

    /** A published course with a teacher and one enrolled student. */
    private static Course courseWithEnrolledStudent() {
        Course course = course(1L, "Published", "PUBLISHED");
        com.MarianFinweFeanor.Virtual_Teacher.Model.User teacher = new com.MarianFinweFeanor.Virtual_Teacher.Model.User();
        teacher.setUserId(2L);
        teacher.setEmail(TEACHER);
        teacher.setFirstName("Grace");
        teacher.setLastName("Hopper");
        teacher.setPassword("secret");
        teacher.setRole(com.MarianFinweFeanor.Virtual_Teacher.Model.UserRole.TEACHER);
        teacher.setStatus("ACTIVE");
        teacher.setTeacherApproved(true);
        teacher.setEmailVerified(true);
        teacher.setProfilePicture("/uploads/grace.png");
        course.setTeacher(teacher);
        com.MarianFinweFeanor.Virtual_Teacher.Model.User student = new com.MarianFinweFeanor.Virtual_Teacher.Model.User();
        student.setUserId(3L);
        student.setEmail(STUDENT);
        com.MarianFinweFeanor.Virtual_Teacher.Model.Enrollment enrollment = new com.MarianFinweFeanor.Virtual_Teacher.Model.Enrollment();
        enrollment.setStudent(student);
        enrollment.setCourse(course);
        course.getEnrollments().add(enrollment);
        student.getEnrollments().add(enrollment);
        return course;
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void getCourseById_shouldReturnCourseWithoutStudents_whenItHasEnrolledStudents() throws Exception {
        Course course = courseWithEnrolledStudent();
        given(courseService.getCourseById(1L)).willReturn(Optional.of(course));
        given(courseAccessService.canViewCourse(course, STUDENT)).willReturn(true);

        mockMvc.perform(get("/api/courses/{id}", 1).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.courseId").value(1))
                .andExpect(jsonPath("$.teacher.userId").value(2))
                .andExpect(jsonPath("$.teacher.courses").doesNotExist())
                .andExpect(jsonPath("$.students").doesNotExist());
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void getAllCourses_shouldReturnCoursesWithoutStudents_whenTheyHaveEnrolledStudents() throws Exception {
        given(courseService.getVisibleCourses(STUDENT, false)).willReturn(List.of(courseWithEnrolledStudent()));

        mockMvc.perform(get("/api/courses").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].courseId").value(1))
                .andExpect(jsonPath("$[0].students").doesNotExist());
    }

    // --- Audit issue 18: GET /api/courses/{id}/students, course's own teacher or an admin ---

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void getCourseStudents_shouldListEnrolments_forTheCoursesTeacher() throws Exception {
        Course course = courseWithEnrolledStudent();
        com.MarianFinweFeanor.Virtual_Teacher.Model.Enrollment enrollment = course.getEnrollments().iterator().next();
        enrollment.getStudent().setFirstName("Ada");
        enrollment.getStudent().setLastName("Lovelace");
        enrollment.getStudent().setPassword("secret");
        enrollment.setAverageGrade(72.5);
        enrollment.setEnrolledAt(java.time.LocalDateTime.of(2026, 12, 1, 10, 0));
        given(courseService.getCourseById(1L)).willReturn(Optional.of(course));
        given(enrollmentService.getEnrollmentsInCourse(1L)).willReturn(List.of(enrollment));

        mockMvc.perform(get("/api/courses/{id}/students", 1).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].userId").value(3))
                .andExpect(jsonPath("$[0].firstName").value("Ada"))
                .andExpect(jsonPath("$[0].lastName").value("Lovelace"))
                .andExpect(jsonPath("$[0].email").value(STUDENT))
                .andExpect(jsonPath("$[0].completionStatus").value("IN_PROGRESS"))
                .andExpect(jsonPath("$[0].averageGrade").value(72.5))
                .andExpect(jsonPath("$[0].enrolledAt").value("2026-12-01T10:00:00"))
                .andExpect(jsonPath("$[0].password").doesNotExist())
                .andExpect(jsonPath("$[0].role").doesNotExist())
                .andExpect(jsonPath("$[0].course").doesNotExist());

        verify(userService).ensureApprovedTeacher(TEACHER);
        verify(courseAccessService).ensureCanManageCourse(course, TEACHER);
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void getCourseStudents_shouldAnswer403_forATeacherOfAnotherCourse() throws Exception {
        Course course = course(1L, "Java", "PUBLISHED");
        given(courseService.getCourseById(1L)).willReturn(Optional.of(course));
        doThrow(new org.springframework.security.access.AccessDeniedException("not yours"))
                .when(courseAccessService).ensureCanManageCourse(course, TEACHER);

        mockMvc.perform(get("/api/courses/{id}/students", 1).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("not yours"));

        verify(enrollmentService, never()).getEnrollmentsInCourse(anyLong());
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void getCourseStudents_shouldAnswer403_forTeacherAwaitingApproval() throws Exception {
        doThrow(new org.springframework.security.access.AccessDeniedException("pending approval"))
                .when(userService).ensureApprovedTeacher(TEACHER);

        mockMvc.perform(get("/api/courses/{id}/students", 1).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden());

        verify(enrollmentService, never()).getEnrollmentsInCourse(anyLong());
    }

    // A student is refused by the URL rule before the controller: see SecurityRulesTest
    // (this slice does not load SecurityConfig or method security).

    @Test
    @WithMockUser(username = "admin@test.com", roles = "ADMIN")
    void getCourseStudents_shouldAnswer404_forUnknownCourse() throws Exception {
        given(courseService.getCourseById(99L)).willReturn(Optional.empty());

        mockMvc.perform(get("/api/courses/{id}/students", 99).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());

        verify(enrollmentService, never()).getEnrollmentsInCourse(anyLong());
    }

    // --- Audit issue 19: course JSON shows only the teacher's id and name ---

    /** The teacher's private fields must not appear under the given JSON path. */
    private static org.springframework.test.web.servlet.ResultMatcher teacherIsPublicOnly(String teacher) {
        return result -> {
            for (String field : new String[]{"email", "password", "role", "status", "teacherApproved",
                    "emailVerified", "profilePicture", "enrollments", "courses"}) {
                jsonPath(teacher + "." + field).doesNotExist().match(result);
            }
            jsonPath(teacher + ".userId").value(2).match(result);
            jsonPath(teacher + ".firstName").value("Grace").match(result);
            jsonPath(teacher + ".lastName").value("Hopper").match(result);
        };
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void getCourseById_shouldShowOnlyTheTeachersIdAndName() throws Exception {
        Course course = courseWithEnrolledStudent();
        course.setTopic("Java");
        course.setDescription("Basics");
        course.setLecturesInOrder(true);
        given(courseService.getCourseById(1L)).willReturn(Optional.of(course));
        given(courseAccessService.canViewCourse(course, STUDENT)).willReturn(true);

        mockMvc.perform(get("/api/courses/{id}", 1).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(teacherIsPublicOnly("$.teacher"))
                .andExpect(jsonPath("$.title").value("Published"))
                .andExpect(jsonPath("$.topic").value("Java"))
                .andExpect(jsonPath("$.description").value("Basics"))
                .andExpect(jsonPath("$.passingGrade").value(50.0))
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.attendanceRequired").value(false))
                .andExpect(jsonPath("$.lecturesInOrder").value(true))
                .andExpect(jsonPath("$.enrollments").doesNotExist());
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void getAllCourses_shouldShowOnlyTheTeachersIdAndName() throws Exception {
        given(courseService.getVisibleCourses(STUDENT, false)).willReturn(List.of(courseWithEnrolledStudent()));

        mockMvc.perform(get("/api/courses").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(teacherIsPublicOnly("$[0].teacher"));
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void createCourse_shouldShowOnlyTheTeachersIdAndName() throws Exception {
        given(courseService.createCourseAs(any(Course.class), org.mockito.ArgumentMatchers.eq(TEACHER)))
                .willReturn(courseWithEnrolledStudent());

        mockMvc.perform(post("/api/courses").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Mine\"}"))
                .andExpect(status().isCreated())
                .andExpect(teacherIsPublicOnly("$.teacher"));
    }

    @Test
    @WithMockUser(username = TEACHER, roles = "TEACHER")
    void updateCourse_shouldShowOnlyTheTeachersIdAndName() throws Exception {
        Course course = courseWithEnrolledStudent();
        given(courseService.getCourseById(1L)).willReturn(Optional.of(course));
        given(courseService.updateCourse(org.mockito.ArgumentMatchers.eq(1L), any(Course.class))).willReturn(course);

        mockMvc.perform(put("/api/courses/{id}", 1).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Published\"}"))
                .andExpect(status().isOk())
                .andExpect(teacherIsPublicOnly("$.teacher"));
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void getCourseById_shouldAnswerANullTeacher_whenTheCourseHasNone() throws Exception {
        Course course = course(1L, "Published", "PUBLISHED");
        given(courseService.getCourseById(1L)).willReturn(Optional.of(course));
        given(courseAccessService.canViewCourse(course, STUDENT)).willReturn(true);

        mockMvc.perform(get("/api/courses/{id}", 1).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.courseId").value(1))
                .andExpect(jsonPath("$.teacher").value(org.hamcrest.Matchers.nullValue()));
    }
}
