package com.MarianFinweFeanor.Virtual_Teacher;

import com.MarianFinweFeanor.Virtual_Teacher.Model.*;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.CourseRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.EnrollmentRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.EnrollmentConfirmationMailer;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.ExamService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Audit issue 22: a double click on Enroll. Not transactional, both requests must really commit. */
@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)   // printing a User after the request loads lazy fields
@ActiveProfiles("test")
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:concurrent-enrollment;DB_CLOSE_DELAY=-1")
class ConcurrentEnrollmentTest {

    private static final String ANNA = "anna@test.com";

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private CourseRepository courseRepository;
    @Autowired private EnrollmentRepository enrollmentRepository;
    @MockBean private ExamService examService;
    @MockBean private EnrollmentConfirmationMailer confirmationMailer;

    @Test
    void twoEnrolRequestsAtOnce_shouldEnrolTheStudentOnce() throws Exception {
        saveUser("tina@test.com", UserRole.TEACHER);
        saveUser(ANNA, UserRole.STUDENT);
        Course course = new Course();
        course.setTitle("Java");
        course.setTopic("Programming");
        course.setStatus("PUBLISHED");
        course.setTeacher(userRepository.findByEmail("tina@test.com").orElseThrow());
        Long courseId = courseRepository.save(course).getCourseId();

        // The exam check runs after "already enrolled?" and before the insert: both requests meet there.
        CyclicBarrier bothChecked = new CyclicBarrier(2);
        doAnswer(i -> bothChecked.await(10, TimeUnit.SECONDS))
                .when(examService).ensureExamPassed(anyString(), anyLong());

        Callable<MvcResult> click = () -> mockMvc.perform(
                post("/courses/" + courseId + "/enroll").with(user(ANNA).roles("STUDENT")).with(csrf())).andReturn();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        List<Future<MvcResult>> results;
        try {
            results = executor.invokeAll(List.of(click, click), 30, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        assertThat(enrollmentRepository.findByCourse_CourseId(courseId)).hasSize(1);
        assertThat(List.of(results.get(0).get(), results.get(1).get()))
                .allSatisfy(r -> assertThat(r.getResponse().getRedirectedUrl()).isEqualTo("/courses/" + courseId))
                .extracting(r -> r.getFlashMap().get("msg"))
                .containsExactlyInAnyOrder("Enrolled successfully!", "You’re already enrolled in this course.");
        verify(confirmationMailer, after(500).times(1)).onEnrollmentCreated(any());
        mockMvc.perform(get("/courses/" + courseId).with(user(ANNA).roles("STUDENT"))).andExpect(status().isOk());
    }

    private void saveUser(String email, UserRole role) {
        User user = new User();
        user.setEmail(email);
        user.setPassword("{noop}x");
        user.setFirstName("First");
        user.setLastName("Last");
        user.setRole(role);
        user.setStatus("ACTIVE");
        user.setTeacherApproved(role == UserRole.TEACHER);
        user.setEmailVerified(true);
        userRepository.save(user);
    }
}
