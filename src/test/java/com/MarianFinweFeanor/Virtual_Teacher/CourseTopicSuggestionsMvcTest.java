package com.MarianFinweFeanor.Virtual_Teacher;

import com.MarianFinweFeanor.Virtual_Teacher.Controller.EnrollmentMvcController;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Course;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Model.UserRole;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.EnrollmentRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseAccessService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseResourceService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.EnrollmentService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.ResourceRequestService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** SCRUM-48 follow-up: the teacher course forms suggest topics already in use and save them normalised. */
@ActiveProfiles("test")
@WebMvcTest(EnrollmentMvcController.class)
@AutoConfigureMockMvc(addFilters = false)
class CourseTopicSuggestionsMvcTest {

    private static final String TEACHER = "tina@test.com";

    @Autowired
    private MockMvc mockMvc;

    @MockBean private com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.ExamService examService;   // SCRUM-16
    @MockBean private com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseGroupService courseGroupService;   // SCRUM-30
    @MockBean private UserService userService;
    @MockBean private CourseService courseService;
    @MockBean private EnrollmentRepository enrollmentRepository;
    @MockBean private EnrollmentService enrollmentService;
    @MockBean private UserRepository userRepository;
    @MockBean private CourseAccessService courseAccessService;
    @MockBean private CourseResourceService courseResourceService;
    @MockBean private ResourceRequestService resourceRequestService;
    @MockBean private com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.AttendanceService attendanceService;   // SCRUM-29
    @MockBean private com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CoursePrerequisiteService prerequisiteService;   // SCRUM-48
    @MockBean private com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CertificateService certificateService;   // SCRUM-47

    private User teacher;
    private Course course;

    @BeforeEach
    void setUp() {
        teacher = new User();
        teacher.setFirstName("Tina");
        teacher.setLastName("Teacher");
        teacher.setEmail(TEACHER);
        teacher.setRole(UserRole.TEACHER);
        teacher.setTeacherApproved(true);

        course = new Course();
        course.setCourseId(10L);
        course.setTitle("Java Basics");
        course.setTopic("Programming");
        course.setDescription("Learn Java");
        course.setStatus("PUBLISHED");
        course.setTeacher(teacher);

        given(courseService.getCourseById(10L)).willReturn(Optional.of(course));
        given(courseService.getVisibleCourses(null, false)).willReturn(List.of(course));
        given(userService.findByEmail(TEACHER)).willReturn(teacher);
        given(courseService.getTopicSuggestions()).willReturn(List.of("Java", "Programming"));
    }

    private static TestingAuthenticationToken asTeacher() {
        return new TestingAuthenticationToken(TEACHER, null, "ROLE_TEACHER");
    }

    @Test
    void addCourseForm_shouldSuggestTopicsInUse() throws Exception {
        mockMvc.perform(get("/courses/add").principal(asTeacher()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("list=\"topic-suggestions\"")))
                .andExpect(content().string(containsString("<datalist id=\"topic-suggestions\">")))
                .andExpect(content().string(containsString("<option value=\"Java\"></option>")))
                .andExpect(content().string(containsString("<option value=\"Programming\"></option>")));
    }

    @Test
    void addCourse_shouldStillSuggestTopics_whenTheFormIsShownAgain() throws Exception {
        mockMvc.perform(post("/courses/add").principal(asTeacher())
                        .param("title", "Java Basics")
                        .param("topic", "Java")
                        .param("passingGrade", "not-a-number"))   // binding error
                .andExpect(status().isOk())
                .andExpect(view().name("add-course"))
                .andExpect(content().string(containsString("<option value=\"Programming\"></option>")));
        verify(courseService, never()).createCourse(any(Course.class));
    }

    @Test
    void addCourse_shouldSaveTheTopicNormalised() throws Exception {
        mockMvc.perform(post("/courses/add").principal(asTeacher())
                        .param("title", "Java Basics")
                        .param("topic", "  Java    Basics "))
                .andExpect(status().is3xxRedirection());

        ArgumentCaptor<Course> saved = ArgumentCaptor.forClass(Course.class);
        verify(courseService).createCourse(saved.capture());
        assertThat(saved.getValue().getTopic()).isEqualTo("Java Basics");
    }

    @Test
    void editCourseForm_shouldSuggestTopicsInUse_withTheCurrentTopicFilledIn() throws Exception {
        mockMvc.perform(get("/courses/10/edit").principal(asTeacher()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("list=\"topic-suggestions\"")))
                .andExpect(content().string(containsString("value=\"Programming\"")))
                .andExpect(content().string(containsString("<option value=\"Java\"></option>")));
    }

    @Test
    void editCourse_shouldSaveTheTopicNormalised() throws Exception {
        mockMvc.perform(post("/courses/10/edit").principal(asTeacher())
                        .param("title", "Java Basics")
                        .param("topic", " Java \t Basics "))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/courses/10"));

        ArgumentCaptor<Course> saved = ArgumentCaptor.forClass(Course.class);
        verify(courseService).updateCourse(eq(10L), saved.capture());
        assertThat(saved.getValue().getTopic()).isEqualTo("Java Basics");
    }
}
