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
}
