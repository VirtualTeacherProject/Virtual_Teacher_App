package com.MarianFinweFeanor.Virtual_Teacher;

import com.MarianFinweFeanor.Virtual_Teacher.Config.AdminSeeder;
import com.MarianFinweFeanor.Virtual_Teacher.Config.DefaultAdmin;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Model.UserRole;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Audit issue 24: which admin account is created at startup. */
@ExtendWith(MockitoExtension.class)
class AdminSeederTest {

    private static final String LOCAL_EMAIL = "admin1@example.com";
    private static final String LOCAL_PASSWORD = "Admin12345";

    @Mock private UserRepository userRepository;
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

    @Test
    void production_shouldCreateTheAdminFromTheSettings() {
        seed("prod", " owner@site.test ", "a-long-secret");   // spaces around the email are ignored

        User admin = savedUser();
        assertThat(admin.getEmail()).isEqualTo("owner@site.test");
        assertThat(passwordEncoder.matches("a-long-secret", admin.getPassword())).isTrue();
        assertThat(admin.getRole()).isEqualTo(UserRole.ADMIN);
        assertThat(admin.getStatus()).isEqualTo("ACTIVE");
        assertThat(admin.isEmailVerified()).isTrue();
    }

    @ParameterizedTest
    @CsvSource({
            "'', ''",
            "owner@site.test, ''",
            "owner@site.test, '   '",
            "'', a-long-secret",
            "not-an-email, a-long-secret",
            "owner@site.test, " + LOCAL_PASSWORD})
    void production_withMissingOrUnusableSettings_shouldCreateNothing(String email, String password) {
        seed("prod", email, password);

        verify(userRepository, never()).save(any());
    }

    @ParameterizedTest
    @CsvSource({"ADMIN", "STUDENT"})
    void production_shouldNotChangeAnExistingAccount(UserRole role) {
        User existing = new User();
        existing.setRole(role);
        when(userRepository.findByEmail("owner@site.test")).thenReturn(Optional.of(existing));

        seed("prod", "owner@site.test", "a-long-secret");

        verify(userRepository, never()).save(any());
        assertThat(existing.getRole()).isEqualTo(role);
    }

    @Test
    void locally_shouldCreateTheDefaultAdmin() {
        seed("default", "", "");

        User admin = savedUser();
        assertThat(admin.getEmail()).isEqualTo(LOCAL_EMAIL);
        assertThat(passwordEncoder.matches(LOCAL_PASSWORD, admin.getPassword())).isTrue();
        assertThat(admin.getRole()).isEqualTo(UserRole.ADMIN);
    }

    @Test
    void locally_shouldCreateTheDefaultAdminOnlyOnce() {
        when(userRepository.findByEmail(LOCAL_EMAIL)).thenReturn(Optional.of(new User()));

        seed("default", "", "");

        verify(userRepository, never()).save(any());
    }

    private void seed(String profile, String email, String password) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profile);
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            new AdminSeeder(userRepository, passwordEncoder, factory.getValidator(),
                    new DefaultAdmin(environment, passwordEncoder), email, password).run();
        }
    }

    private User savedUser() {
        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        return saved.getValue();
    }
}
