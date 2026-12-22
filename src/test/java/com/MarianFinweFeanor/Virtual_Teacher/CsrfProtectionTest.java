package com.MarianFinweFeanor.Virtual_Teacher;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Audit issue 5: web forms need a CSRF token, /api/** does not (see SecurityConfig).
 * Every request is either refused before a controller runs or targets a missing id,
 * so no data is changed.
 */
@SpringBootTest
@AutoConfigureMockMvc
class CsrfProtectionTest {

    private static final String ADMIN = "admin1@example.com"; // seeded at startup

    @Autowired
    private MockMvc mockMvc;

    @Test
    void webFormPost_withoutToken_shouldBeRefused() throws Exception {
        mockMvc.perform(post("/courses/1/enroll"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/courses/1/enroll").with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    void webFormPost_withToken_shouldReachTheNormalRules() throws Exception {
        // past the CSRF check, an anonymous visitor is sent to the login page as before
        mockMvc.perform(post("/courses/1/enroll").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    void webFormPost_withWrongToken_shouldBeRefused() throws Exception {
        mockMvc.perform(post("/courses/1/enroll").with(csrf().useInvalidToken()))
                .andExpect(status().isForbidden());
    }

    @Test
    void login_shouldNeedTheToken() throws Exception {
        mockMvc.perform(post("/login").param("username", ADMIN).param("password", "wrong"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/login").param("username", ADMIN).param("password", "wrong").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void logout_shouldBeAPostWithTheToken() throws Exception {
        mockMvc.perform(post("/logout").with(user(ADMIN).roles("ADMIN")).with(csrf()))
                .andExpect(redirectedUrl("/"))
                .andExpect(unauthenticated());
        mockMvc.perform(post("/logout").with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isForbidden());
        // a link (GET) or another site's image tag can no longer log the user out
        mockMvc.perform(get("/logout").with(user(ADMIN).roles("ADMIN")))
                .andExpect(authenticated());
    }

    @Test
    @WithMockUser(username = ADMIN, roles = "ADMIN")
    void restApi_shouldNotNeedTheToken() throws Exception {
        // these reach the controllers (missing ids, refused role), so the exemption works
        mockMvc.perform(delete("/api/courses/999999999"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/users/999999999"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"csrf-test@test.com\",\"password\":\"Password123\","
                                + "\"firstName\":\"Csrf\",\"lastName\":\"Test\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void loginPage_shouldCarryTheToken() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"_csrf\"")));
    }

    @Test
    void navbar_shouldLogOutWithAPostFormCarryingTheToken() throws Exception {
        String logoutForm = "(?s).*<form action=\"/logout\" method=\"post\">\\s*"
                + "<input type=\"hidden\" name=\"_csrf\" value=\"[^\"]+\"/?>.*";
        mockMvc.perform(get("/home").with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(matchesPattern(logoutForm)));
        mockMvc.perform(get("/admin").with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"_csrf\"")))
                .andExpect(content().string(containsString("action=\"/logout\" method=\"post\"")));
    }
}
