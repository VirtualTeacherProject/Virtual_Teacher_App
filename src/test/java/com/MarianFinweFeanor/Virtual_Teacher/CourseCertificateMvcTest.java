package com.MarianFinweFeanor.Virtual_Teacher;

import com.MarianFinweFeanor.Virtual_Teacher.Controller.EnrollmentMvcController;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Course;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Enrollment;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Model.UserRole;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.EnrollmentRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.*;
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
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** SCRUM-47: downloading the PDF certificate and the links to it. */
@ActiveProfiles("test")
@WebMvcTest(EnrollmentMvcController.class)
@AutoConfigureMockMvc(addFilters = false)
class CourseCertificateMvcTest {

    private static final String STUDENT = "anna@test.com";
    private static final byte[] PDF = "%PDF-1.7 test".getBytes();

    @Autowired private MockMvc mockMvc;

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
    @MockBean private AttendanceService attendanceService;
    @MockBean private CoursePrerequisiteService prerequisiteService;
    @MockBean private CertificateService certificateService;

    private Course course;
    private Enrollment enrollment;
    private Principal principal;

    @BeforeEach
    void setUp() {
        User student = new User();
        student.setEmail(STUDENT);
        student.setFirstName("Anna");
        student.setLastName("Petrova");
        student.setRole(UserRole.STUDENT);

        course = new Course();
        course.setCourseId(10L);
        course.setTitle("Java Basics");
        course.setStatus("PUBLISHED");

        enrollment = new Enrollment();
        enrollment.setStudent(student);
        enrollment.setCourse(course);
        enrollment.setCompletionStatus(Enrollment.CompletionStatus.COMPLETED);

        given(enrollmentRepository.findByStudent_EmailAndCourse_CourseId(STUDENT, 10L))
                .willReturn(Optional.of(enrollment));
        given(userRepository.findByEmail(STUDENT)).willReturn(Optional.of(student));
        given(userService.findByEmail(STUDENT)).willReturn(student);
        given(userService.getEnrolledCourses(STUDENT)).willReturn(Set.of(course));
        given(certificateService.fileName(enrollment)).willReturn("certificate-java-basics.pdf");
        principal = new TestingAuthenticationToken(STUDENT, "n/a", "ROLE_STUDENT");
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void download_shouldReturnThePdf_whenEligible() throws Exception {
        given(certificateService.isEligible(enrollment)).willReturn(true);
        given(certificateService.renderCertificate(enrollment)).willReturn(PDF);

        mockMvc.perform(get("/courses/10/certificate").principal(principal))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"certificate-java-basics.pdf\""))
                .andExpect(content().bytes(PDF));
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void download_shouldRedirectWithError_whenNotEligible() throws Exception {
        given(certificateService.isEligible(enrollment)).willReturn(false);

        mockMvc.perform(get("/courses/10/certificate").principal(principal))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/courses/10"))
                .andExpect(flash().attribute("error",
                        "A certificate is available only after you complete and pass the course."));

        verify(certificateService, never()).renderCertificate(any());
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void download_shouldBeNotFound_whenNotEnrolled() throws Exception {
        given(enrollmentRepository.findByStudent_EmailAndCourse_CourseId(STUDENT, 11L))
                .willReturn(Optional.empty());

        mockMvc.perform(get("/courses/11/certificate").principal(principal))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void courseDetail_shouldShowDownloadButton_onlyWhenEligible() throws Exception {
        given(courseService.getCourseById(10L)).willReturn(Optional.of(course));
        given(certificateService.isEligible(enrollment)).willReturn(true);

        mockMvc.perform(get("/courses/10").principal(principal))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/courses/10/certificate")));

        given(certificateService.isEligible(enrollment)).willReturn(false);

        mockMvc.perform(get("/courses/10").principal(principal))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("/courses/10/certificate"))));
    }

    @Test
    @WithMockUser(username = STUDENT, roles = "STUDENT")
    void myCourses_shouldLinkCertificatesOfPassedCourses() throws Exception {
        Course other = new Course();
        other.setCourseId(11L);
        other.setTitle("SQL");
        Enrollment inProgress = new Enrollment();
        inProgress.setCourse(other);
        given(userService.getEnrolledCourses(STUDENT)).willReturn(new java.util.LinkedHashSet<>(List.of(course, other)));
        given(enrollmentRepository.findByStudent_Email(STUDENT)).willReturn(List.of(enrollment, inProgress));
        given(certificateService.isEligible(enrollment)).willReturn(true);
        given(certificateService.isEligible(inProgress)).willReturn(false);

        mockMvc.perform(get("/courses/my-courses").principal(principal))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/courses/10/certificate")))
                .andExpect(content().string(not(containsString("/courses/11/certificate"))));
    }
}
