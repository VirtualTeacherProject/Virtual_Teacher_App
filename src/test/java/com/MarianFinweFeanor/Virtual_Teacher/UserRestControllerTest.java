package com.MarianFinweFeanor.Virtual_Teacher;

import com.MarianFinweFeanor.Virtual_Teacher.Controller.RestController.UserRestController;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.UserService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.UserServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@WebMvcTest(UserRestController.class)
class UserRestControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private UserService userService;

    @MockBean
    private UserRepository userRepository;

    @Test
    @WithMockUser
    void getUserById_shouldReturnUser_whenUserExists() throws Exception {
        User user = new User();
        user.setUserId(1L);
        user.setFirstName("Umut");
        user.setLastName("Yildirim");
        user.setEmail("umut@test.com");

        given(userService.getUserById(1L)).willReturn(Optional.of(user));

        mockMvc.perform(get("/api/users/{id}", 1)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.userId").value(1))
                .andExpect(jsonPath("$.firstName").value("Umut"))
                .andExpect(jsonPath("$.lastName").value("Yildirim"))
                .andExpect(jsonPath("$.email").value("umut@test.com"));
    }

    @Test
    @WithMockUser //404 REST test
    void getUserById_shouldReturn404_whenUserDoesNotExist() throws Exception {
        given(userService.getUserById(99L)).willReturn(Optional.empty());

        mockMvc.perform(get("/api/users/{id}", 99)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());
    }

    // --- SCRUM-53: POST /api/users is create-only ------------------------------

    private static final String SIGN_UP_JSON = """
            {"email":"api@test.com","password":"12345678","firstName":"Api","lastName":"User",
             "role":"%s","userId":1,"status":"PASSIVE","teacherApproved":true}""";

    @Test
    @WithMockUser
    void createUser_shouldRegisterWithThePassword_andIgnoreUserIdAndFlags() throws Exception {
        given(userService.registerUser(org.mockito.ArgumentMatchers.any()))
                .willAnswer(inv -> inv.getArgument(0));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/users")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SIGN_UP_JSON.formatted("TEACHER")))
                .andExpect(status().isCreated());

        org.mockito.ArgumentCaptor<User> captor = org.mockito.ArgumentCaptor.forClass(User.class);
        org.mockito.Mockito.verify(userService).registerUser(captor.capture());
        User bound = captor.getValue();
        org.junit.jupiter.api.Assertions.assertNull(bound.getUserId());
        org.junit.jupiter.api.Assertions.assertEquals("12345678", bound.getPassword());   // was dropped before
        org.junit.jupiter.api.Assertions.assertNull(bound.getStatus());
        org.junit.jupiter.api.Assertions.assertFalse(bound.isTeacherApproved());
        org.mockito.Mockito.verify(userService, org.mockito.Mockito.never()).saveUser(org.mockito.ArgumentMatchers.any());
    }

    @Test
    @WithMockUser
    void createUser_shouldAnswer400_whenTheRoleIsAdmin() throws Exception {
        given(userService.registerUser(org.mockito.ArgumentMatchers.any()))
                .willThrow(new IllegalArgumentException("You can register only as a student or a teacher."));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/users")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SIGN_UP_JSON.formatted("ADMIN")))
                .andExpect(status().isBadRequest());
    }

    // --- Audit issue 14: unknown ids and emails answer 404 JSON, not 500 ----------

    @Test
    @WithMockUser
    void getByEmail_shouldReturnUser_whenEmailExists() throws Exception {
        User user = new User();
        user.setUserId(7L);
        user.setEmail("known@test.com");
        given(userService.findByEmail("known@test.com")).willReturn(user);

        mockMvc.perform(get("/api/users/email/{email}", "known@test.com")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(7))
                .andExpect(jsonPath("$.email").value("known@test.com"));
    }

    @Test
    @WithMockUser
    void getByEmail_shouldReturn404Json_whenEmailIsUnknown() throws Exception {
        given(userService.findByEmail("nobody@test.com"))
                .willThrow(new com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException("User", "nobody@test.com"));

        mockMvc.perform(get("/api/users/email/{email}", "nobody@test.com")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.path").value("/api/users/email/nobody@test.com"));
    }

    @Test
    @WithMockUser
    void getAllUsers_shouldReturn404Json_whenTheServiceFindsNothing() throws Exception {
        // the controller rethrows as ResponseStatusException(NOT_FOUND)
        given(userService.getAllUsers("x", null, null))
                .willThrow(new com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException("User", "x"));

        mockMvc.perform(get("/api/users").param("firstName", "x")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @WithMockUser
    void deleteUser_shouldReturn404Json_whenUserIsUnknown() throws Exception {
        org.mockito.Mockito.doThrow(new com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException("User", 99L))
                .when(userService).deleteUserById(99L);

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/users/{id}", 99)
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    // Audit issue 17: user JSON must not follow courses -> students -> courses
    @Test
    @WithMockUser
    void getUserById_shouldReturnUserWithoutCourses_whenTheUserIsEnrolled() throws Exception {
        User user = new User();
        user.setUserId(1L);
        user.setEmail("umut@test.com");
        User other = new User();
        other.setUserId(2L);
        com.MarianFinweFeanor.Virtual_Teacher.Model.Course course = new com.MarianFinweFeanor.Virtual_Teacher.Model.Course();
        course.setCourseId(5L);
        for (User student : java.util.List.of(user, other)) {
            com.MarianFinweFeanor.Virtual_Teacher.Model.Enrollment enrollment = new com.MarianFinweFeanor.Virtual_Teacher.Model.Enrollment();
            enrollment.setStudent(student);
            enrollment.setCourse(course);
            student.getEnrollments().add(enrollment);
            course.getEnrollments().add(enrollment);
        }
        given(userService.getUserById(1L)).willReturn(Optional.of(user));

        mockMvc.perform(get("/api/users/{id}", 1).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(1))
                .andExpect(jsonPath("$.email").value("umut@test.com"))
                .andExpect(jsonPath("$.courses").doesNotExist());
    }

    /** Audit issue 23 */
    @Test
    @WithMockUser(username = "pending@test.com", roles = "TEACHER")
    void reading_shouldAnswer403Json_forATeacherWaitingForApproval() throws Exception {
        org.mockito.Mockito.doThrow(new org.springframework.security.access.AccessDeniedException("pending"))
                .when(userService).ensureApprovedTeacher("pending@test.com");

        for (String url : new String[]{"/api/users", "/api/users/1", "/api/users/email/known@test.com"}) {
            mockMvc.perform(get(url))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.status").value(403));
        }
        org.mockito.Mockito.verify(userService, org.mockito.Mockito.never()).getUserById(1L);
    }
}
