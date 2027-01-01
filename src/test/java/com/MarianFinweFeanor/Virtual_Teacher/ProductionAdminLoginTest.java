package com.MarianFinweFeanor.Virtual_Teacher;

import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Model.UserRole;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.io.IOException;
import java.io.UncheckedIOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Audit issue 24: the whole app with the "prod" profile on PostgreSQL. The admin comes from
 * ADMIN_EMAIL and ADMIN_PASSWORD, and the public local admin account cannot log in.
 */
@SpringBootTest(properties = {"ADMIN_EMAIL=owner@site.test", "ADMIN_PASSWORD=a-long-secret"})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)   // printing the users fails: their enrolments are lazy
@ActiveProfiles("prod")
@DirtiesContext   // closes the connections before the database stops
class ProductionAdminLoginTest {

    private static final String LOCAL_EMAIL = "admin1@example.com";
    private static final String LOCAL_PASSWORD = "Admin12345";

    private static final EmbeddedPostgres POSTGRES = startPostgres();

    private static EmbeddedPostgres startPostgres() {
        try {
            return EmbeddedPostgres.builder().start();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> POSTGRES.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
    }

    @AfterAll
    static void stopPostgres() throws IOException {
        POSTGRES.close();
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void theAdminFromTheSettings_shouldLogInAndOpenTheAdminPage() throws Exception {
        MockHttpSession session = (MockHttpSession) login("owner@site.test", "a-long-secret")
                .andExpect(redirectedUrl("/home"))
                .andReturn().getRequest().getSession();

        mockMvc.perform(get("/admin/users").session(session)).andExpect(status().isOk());
    }

    @Test
    void theLocalAdmin_shouldNotBeCreated_andNotLogInWithThePublicPassword() throws Exception {
        assertThat(userRepository.findByEmail(LOCAL_EMAIL)).isEmpty();

        // an account left over from before this rule
        User old = new User();
        old.setEmail(LOCAL_EMAIL);
        old.setPassword(passwordEncoder.encode(LOCAL_PASSWORD));
        old.setFirstName("Admin1");
        old.setLastName("Admin1");
        old.setRole(UserRole.ADMIN);
        old.setStatus("ACTIVE");
        old.setEmailVerified(true);
        old = userRepository.save(old);
        try {
            login(LOCAL_EMAIL, LOCAL_PASSWORD)
                    .andExpect(redirectedUrl("/login?error"))
                    .andExpect(unauthenticated());

            // with its own password it is an ordinary account again
            old.setPassword(passwordEncoder.encode("another-secret"));
            userRepository.save(old);
            login(LOCAL_EMAIL, "another-secret").andExpect(redirectedUrl("/home"));
        } finally {
            userRepository.delete(old);
        }
    }

    private ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(post("/login").param("username", email).param("password", password).with(csrf()));
    }
}
