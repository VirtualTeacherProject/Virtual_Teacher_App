package com.MarianFinweFeanor.Virtual_Teacher;

import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Model.UserRole;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Audit issue 26: Anna changes her password on the profile page, with real logins. */
@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:password-change;DB_CLOSE_DELAY=-1")
class PasswordChangeFlowTest {

    private static final String ANNA = "anna@test.com";
    private static final String OLD = "old-password";
    private static final String NEW = "new-password";

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;

    private User anna;

    @BeforeEach
    void setUp() {
        User user = new User();
        user.setEmail(ANNA);
        user.setPassword("{noop}" + OLD);
        user.setFirstName("Anna");
        user.setLastName("Test");
        user.setRole(UserRole.STUDENT);
        user.setStatus("ACTIVE");
        user.setEmailVerified(true);
        anna = userRepository.save(user);
    }

    @AfterEach
    void removeAnna() {
        userRepository.deleteById(anna.getUserId());
    }

    private ResultActions tryLogin(String password) throws Exception {
        return mockMvc.perform(post("/login").with(csrf()).param("username", ANNA).param("password", password));
    }

    private MockHttpSession login() throws Exception {
        return (MockHttpSession) tryLogin(OLD).andExpect(redirectedUrl("/home"))
                .andReturn().getRequest().getSession();
    }

    private ResultActions change(MockHttpSession session, String current, String next, String again) throws Exception {
        return mockMvc.perform(post("/profile/password").session(session).with(csrf())
                .param("currentPassword", current).param("newPassword", next).param("confirmPassword", again));
    }

    private void assertRefused(ResultActions result, String message) throws Exception {
        result.andExpect(redirectedUrl("/profile")).andExpect(flash().attribute("passwordError", message));
        assertThat(userRepository.findByEmail(ANNA).orElseThrow().getPassword()).isEqualTo("{noop}" + OLD);
    }

    @Test
    void theNewPassword_shouldReplaceTheOldOne_andBeStoredAsAHash() throws Exception {
        MockHttpSession session = login();

        change(session, OLD, NEW, NEW).andExpect(redirectedUrl("/login?passwordChanged"));

        assertThat(session.isInvalid()).isTrue();
        mockMvc.perform(get("/login").param("passwordChanged", ""))
                .andExpect(content().string(containsString("Your password was changed.")));
        tryLogin(OLD).andExpect(redirectedUrl("/login?error"));
        tryLogin(NEW).andExpect(redirectedUrl("/home"));
        assertThat(userRepository.findByEmail(ANNA).orElseThrow().getPassword()).startsWith("{bcrypt}");
    }

    @Test
    void otherSessions_shouldEnd() throws Exception {
        MockHttpSession other = login();
        mockMvc.perform(get("/profile").session(other)).andExpect(status().isOk());

        change(login(), OLD, NEW, NEW).andExpect(redirectedUrl("/login?passwordChanged"));

        mockMvc.perform(get("/profile").session(other)).andExpect(redirectedUrl("/login?ended"));
    }

    @Test
    void aRefusedChange_shouldKeepThePasswordAndTheSession() throws Exception {
        MockHttpSession session = login();

        assertRefused(change(session, "wrong", NEW, NEW), "The current password is not correct.");
        mockMvc.perform(get("/profile").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(containsString("The current password is not correct."),
                        containsString("action=\"/profile/password\""))));
        assertRefused(change(session, OLD, NEW, NEW + "x"), "The two new passwords are not the same.");
        assertRefused(change(session, OLD, "short", "short"), "The new password must have 8 to 50 characters.");
    }

    @Test
    void visitorsAndRequestsWithoutAToken_shouldBeRefused() throws Exception {
        mockMvc.perform(post("/profile/password").with(csrf())).andExpect(redirectedUrlPattern("**/login"));
        mockMvc.perform(post("/profile/password").session(login()).param("currentPassword", OLD)
                .param("newPassword", NEW).param("confirmPassword", NEW)).andExpect(status().isForbidden());
    }
}
