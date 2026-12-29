package com.MarianFinweFeanor.Virtual_Teacher;

import com.MarianFinweFeanor.Virtual_Teacher.Service.LectureServiceImpl;
import com.MarianFinweFeanor.Virtual_Teacher.Controller.RestController.LecturesRestController;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Course;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Lecture;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseAccessService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.LectureService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** SCRUM-52: lectures can be changed over the API only by the course's own teacher or an admin. */
@ActiveProfiles("test")
@WebMvcTest(LecturesRestController.class)
@WithMockUser(username = LecturesRestControllerTest.TEACHER, roles = "TEACHER")
class LecturesRestControllerTest {

    static final String TEACHER = "teacher@test.com";

    @Autowired private MockMvc mockMvc;

    @MockBean private LectureService lectureService;
    @MockBean private CourseService courseService;
    @MockBean private CourseAccessService courseAccessService;
    @MockBean private com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.UserService userService;
    @MockBean private UserRepository userRepository;

    private Course course;

    @BeforeEach
    void setUp() {
        course = new Course();
        course.setCourseId(1L);
        Lecture lecture = new Lecture();
        lecture.setLectureId(5L);
        lecture.setCourse(course);
        given(courseService.getCourseById(1L)).willReturn(Optional.of(course));
        given(lectureService.getLecturesById(5L)).willReturn(Optional.of(lecture));
    }

    private void notTheOwner() {
        doThrow(new AccessDeniedException("not yours")).when(courseAccessService).ensureCanManageCourse(course, TEACHER);
    }

    @Test
    void createLecture_shouldWork_inOwnCourse() throws Exception {
        given(lectureService.createLectures(any())).willAnswer(inv -> inv.getArgument(0));

        mockMvc.perform(post("/api/lectures").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"New\",\"course\":{\"courseId\":1}}"))
                .andExpect(status().isOk());

        verify(lectureService).createLectures(any());
    }

    @Test
    void createLecture_shouldAnswer403_inAnotherTeachersCourse() throws Exception {
        notTheOwner();

        mockMvc.perform(post("/api/lectures").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"New\",\"course\":{\"courseId\":1}}"))
                .andExpect(status().isForbidden());

        verify(lectureService, never()).createLectures(any());
    }

    @Test
    void createLecture_shouldAnswer400_withoutACourse() throws Exception {
        mockMvc.perform(post("/api/lectures").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"New\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void updateAndDelete_shouldAnswer403_forAnotherTeachersLecture() throws Exception {
        notTheOwner();

        mockMvc.perform(put("/api/lectures/5").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Mine now\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/lectures/5").with(csrf()))
                .andExpect(status().isForbidden());

        verify(lectureService, never()).updateLecture(anyLong(), any());
        verify(lectureService, never()).delete(anyLong());
    }

    @Test
    void delete_shouldWork_forOwnLecture() throws Exception {
        mockMvc.perform(delete("/api/lectures/5").with(csrf())).andExpect(status().isOk());

        verify(lectureService).delete(5L);
    }

    // Audit issue 14: the ResponseStatusException(NOT_FOUND) answered 500 before
    @Test
    void getLectureById_shouldAnswer404Json_whenUnknown() throws Exception {
        given(lectureService.getLecturesById(99L)).willReturn(Optional.empty());

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/lectures/{id}", 99))
                .andExpect(status().isNotFound())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.status").value(404))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.message")
                        .value("Lecture with id 99 not found"));
    }

    // --- SCRUM-54: invalid lectures answer 400, not 500 ------------------------

    @Test
    void createLecture_shouldAnswer400_whenTitleIsBlank() throws Exception {
        mockMvc.perform(post("/api/lectures").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\" \",\"course\":{\"courseId\":1}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("title")));
        verify(lectureService, never()).createLectures(any());
    }

    @Test
    void createLecture_shouldAnswer400_whenSelfPacedLectureHasNoVideo() throws Exception {
        given(lectureService.createLectures(any())).willThrow(
                new IllegalArgumentException(LectureServiceImpl.VIDEO_URL_REQUIRED));

        mockMvc.perform(post("/api/lectures").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"New\",\"course\":{\"courseId\":1}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(LectureServiceImpl.VIDEO_URL_REQUIRED));
    }

    // --- Audit issue 16: lecture JSON must not follow course -> students -> courses ------

    /** A saved lecture whose course has a teacher and an enrolled student, like the live data. */
    private Lecture savedLectureInCourseWithStudent() {
        com.MarianFinweFeanor.Virtual_Teacher.Model.User teacher = new com.MarianFinweFeanor.Virtual_Teacher.Model.User();
        teacher.setUserId(2L);
        teacher.setEmail(TEACHER);
        com.MarianFinweFeanor.Virtual_Teacher.Model.User student = new com.MarianFinweFeanor.Virtual_Teacher.Model.User();
        student.setUserId(3L);
        student.setEmail("student@test.com");
        course.setTitle("Java");
        course.setTeacher(teacher);
        com.MarianFinweFeanor.Virtual_Teacher.Model.Enrollment enrollment = new com.MarianFinweFeanor.Virtual_Teacher.Model.Enrollment();
        enrollment.setStudent(student);
        enrollment.setCourse(course);
        course.getEnrollments().add(enrollment);
        student.getEnrollments().add(enrollment);

        Lecture saved = new Lecture();
        saved.setLectureId(7L);
        saved.setTitle("New");
        saved.setDescription("");
        saved.setVideoUrl("https://video.example/1");
        saved.setCourse(course);
        saved.setLectureOrder(3);
        return saved;
    }

    @Test
    void createLecture_shouldReturnFlatJson_whenTheCourseHasStudents() throws Exception {
        given(lectureService.createLectures(any())).willReturn(savedLectureInCourseWithStudent());

        mockMvc.perform(post("/api/lectures").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"New\",\"course\":{\"courseId\":1}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lectureId").value(7))
                .andExpect(jsonPath("$.title").value("New"))
                .andExpect(jsonPath("$.videoUrl").value("https://video.example/1"))
                .andExpect(jsonPath("$.courseId").value(1))
                .andExpect(jsonPath("$.courseTitle").value("Java"))
                .andExpect(jsonPath("$.lectureOrder").value(3))
                .andExpect(jsonPath("$.course").doesNotExist());
    }

    @Test
    void readAndUpdate_shouldReturnFlatJson_whenTheCourseHasStudents() throws Exception {
        Lecture saved = savedLectureInCourseWithStudent();
        given(lectureService.getAllLectures()).willReturn(java.util.List.of(saved));
        given(lectureService.getLecturesById(7L)).willReturn(Optional.of(saved));
        given(lectureService.updateLecture(any(), any())).willReturn(saved);

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/lectures"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].lectureId").value(7))
                .andExpect(jsonPath("$[0].courseId").value(1))
                .andExpect(jsonPath("$[0].course").doesNotExist());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/lectures/7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lectureId").value(7))
                .andExpect(jsonPath("$.course").doesNotExist());
        mockMvc.perform(put("/api/lectures/7").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"New\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.courseId").value(1))
                .andExpect(jsonPath("$.course").doesNotExist());
    }

    @Test
    void createAndUpdate_shouldAnswer400_whenTheDatabaseRejectsTheLecture() throws Exception {
        given(lectureService.createLectures(any())).willThrow(
                new org.springframework.dao.DataIntegrityViolationException("NULL not allowed"));
        given(lectureService.updateLecture(any(), any())).willThrow(
                new org.springframework.dao.DataIntegrityViolationException("value too long"));

        mockMvc.perform(post("/api/lectures").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"New\",\"course\":{\"courseId\":1}}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/lectures/5").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"New\"}"))
                .andExpect(status().isBadRequest());
    }

    /** Audit issue 23 */
    @Test
    void reading_shouldAnswer403Json_forATeacherWaitingForApproval() throws Exception {
        doThrow(new AccessDeniedException("pending")).when(userService).ensureApprovedTeacher(TEACHER);

        for (String url : new String[]{"/api/lectures", "/api/lectures/5"}) {
            mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(url))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.status").value(403))
                    .andExpect(jsonPath("$.videoUrl").doesNotExist());
        }
        org.mockito.Mockito.verifyNoInteractions(lectureService);
    }
}
