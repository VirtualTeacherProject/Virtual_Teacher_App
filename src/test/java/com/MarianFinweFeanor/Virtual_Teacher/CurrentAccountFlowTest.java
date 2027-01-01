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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Audit issue 25: Ada, an admin, changes accounts on the admin page while their users are logged in.
 * Everyone logs in through the form and keeps the same session.
 */
@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)   // printing the users fails: their enrolments are lazy
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:current-account;DB_CLOSE_DELAY=-1")
class CurrentAccountFlowTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;

    private User ada;
    private User tom;
    private MockHttpSession adaSession;

    @BeforeEach
    void setUp() throws Exception {
        ada = person("ada", UserRole.ADMIN);
        tom = person("tom", UserRole.STUDENT);
        adaSession = login("ada");
    }

    @AfterEach
    void removeAccounts() {
        userRepository.deleteAll(userRepository.findAll().stream()
                .filter(u -> u.getEmail().endsWith("@test.com")).toList());
    }

    private User person(String name, UserRole role) {
        User user = new User();
        user.setEmail(name + "@test.com");
        user.setPassword("{noop}secret");
        user.setFirstName(name);
        user.setLastName("Test");
        user.setRole(role);
        user.setStatus("ACTIVE");
        user.setEmailVerified(true);
        return userRepository.save(user);
    }

    private MockHttpSession login(String name) throws Exception {
        return (MockHttpSession) mockMvc.perform(post("/login").with(csrf())
                        .param("username", name + "@test.com").param("password", "secret"))
                .andExpect(redirectedUrl("/home"))
                .andReturn().getRequest().getSession();
    }

    private ResultActions open(MockHttpSession session, String url) throws Exception {
        return mockMvc.perform(get(url).session(session));
    }

    private ResultActions send(MockHttpSession session, MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.session(session).with(csrf()));
    }

    private void adaClicks(User user, String action) throws Exception {
        send(adaSession, post("/admin/users/" + user.getUserId() + "/" + action))
                .andExpect(redirectedUrl("/admin/users"))
                .andExpect(flash().attributeExists("msg"));
    }

    @Test
    void aDeactivatedUser_shouldBeLoggedOut_atTheNextPage() throws Exception {
        MockHttpSession tomSession = login("tom");
        open(tomSession, "/home").andExpect(status().isOk());

        adaClicks(tom, "deactivate");

        // a public page too: the session ends wherever they click
        open(tomSession, "/courses").andExpect(redirectedUrl("/login?ended"));
        assertThat(tomSession.isInvalid()).isTrue();
        mockMvc.perform(get("/login").param("ended", ""))
                .andExpect(content().string(containsString("You have been logged out.")));
    }

    @Test
    void aDeactivatedUser_shouldNotSendAForm() throws Exception {
        MockHttpSession tomSession = login("tom");
        adaClicks(tom, "deactivate");

        send(tomSession, post("/courses/1/enroll")).andExpect(redirectedUrl("/login?ended"));
    }

    @Test
    void aDeactivatedUser_shouldGet401Json_fromTheApi() throws Exception {
        MockHttpSession tomSession = login("tom");
        open(tomSession, "/api/courses").andExpect(status().isOk());

        adaClicks(tom, "deactivate");

        open(tomSession, "/api/courses")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.path").value("/api/courses"));
        assertThat(tomSession.isInvalid()).isTrue();
    }

    @Test
    void aDeletedUser_shouldBeLoggedOut() throws Exception {
        MockHttpSession tomSession = login("tom");

        adaClicks(tom, "delete");

        open(tomSession, "/home").andExpect(redirectedUrl("/login?ended"));
    }

    @Test
    void aDemotedAdmin_shouldLoseTheAdminPages_andNotPromoteThemselvesAgain() throws Exception {
        User bob = person("bob", UserRole.ADMIN);
        MockHttpSession bobSession = login("bob");
        open(bobSession, "/admin/users").andExpect(status().isOk());

        adaClicks(bob, "make-student");

        open(bobSession, "/admin/users").andExpect(status().isForbidden());
        open(bobSession, "/api/users").andExpect(status().isForbidden());
        send(bobSession, post("/admin/users/" + bob.getUserId() + "/make-admin")).andExpect(status().isForbidden());
        assertThat(userRepository.findByEmail("bob@test.com").orElseThrow().getRole()).isEqualTo(UserRole.STUDENT);
        open(bobSession, "/home").andExpect(status().isOk());   // still logged in, as a student
    }

    @Test
    void aNewAdmin_shouldGetTheAdminPages_withoutLoggingInAgain() throws Exception {
        MockHttpSession tomSession = login("tom");
        open(tomSession, "/admin/users").andExpect(status().isForbidden());

        adaClicks(tom, "make-admin");

        open(tomSession, "/admin/users").andExpect(status().isOk());
    }

    @Test
    void anAdmin_shouldNotChangeTheirOwnRole() throws Exception {
        for (String action : new String[]{"make-student", "make-teacher"}) {
            send(adaSession, post("/admin/users/" + ada.getUserId() + "/" + action))
                    .andExpect(redirectedUrl("/admin/users"))
                    .andExpect(flash().attribute("error", "You can't change your own role."));
        }
        open(adaSession, "/admin/users").andExpect(status().isOk());
    }

    @Test
    void visitorsWithoutALogin_shouldNotNoticeTheCheck() throws Exception {
        mockMvc.perform(get("/courses")).andExpect(status().isOk());
        mockMvc.perform(get("/home")).andExpect(status().isOk());
        mockMvc.perform(get("/profile")).andExpect(redirectedUrlPattern("**/login"));
    }
}
