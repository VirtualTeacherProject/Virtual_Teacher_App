package com.MarianFinweFeanor.Virtual_Teacher;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

/** Audit issue 24: without the "prod" profile a new database still gets the default admin. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:local-admin-login")
@AutoConfigureMockMvc
class LocalAdminLoginTest {

    @Autowired private MockMvc mockMvc;

    @Test
    void theDefaultAdmin_shouldLogIn() throws Exception {
        mockMvc.perform(post("/login").param("username", "admin1@example.com").param("password", "Admin12345")
                        .with(csrf()))
                .andExpect(redirectedUrl("/home"));
    }
}
