package com.MarianFinweFeanor.Virtual_Teacher.Config;

import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Model.UserRole;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import jakarta.validation.Validator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Creates the first admin at startup, because nobody can register as one (audit issue 24).
 * In production it comes from ADMIN_EMAIL and ADMIN_PASSWORD; everywhere else it is {@link DefaultAdmin}.
 * An existing account is never changed. Wrong settings are logged and do not stop the app.
 */
@Component
@Profile("!test")
public class AdminSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final Validator validator;
    private final DefaultAdmin defaultAdmin;
    private final String configuredEmail;
    private final String configuredPassword;

    public AdminSeeder(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       Validator validator,
                       DefaultAdmin defaultAdmin,
                       @Value("${app.admin.email:}") String configuredEmail,
                       @Value("${app.admin.password:}") String configuredPassword) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.validator = validator;
        this.defaultAdmin = defaultAdmin;
        this.configuredEmail = configuredEmail.trim();
        this.configuredPassword = configuredPassword;
    }

    @Override
    public void run(String... args) {
        if (!defaultAdmin.isProduction()) {
            if (userRepository.findByEmail(DefaultAdmin.EMAIL).isEmpty()) {
                createAdmin(DefaultAdmin.EMAIL, DefaultAdmin.PASSWORD);
            }
            return;
        }

        if (configuredEmail.isEmpty()) {
            log.warn("ADMIN_EMAIL is not set: no admin account is created");
            return;
        }
        Optional<User> existing = userRepository.findByEmail(configuredEmail);
        if (existing.isPresent()) {
            if (existing.get().getRole() != UserRole.ADMIN) {
                log.warn("The account with ADMIN_EMAIL already exists and is not an admin; it is left as it is");
            }
            return;
        }
        // checked after the lookup: ADMIN_PASSWORD may be removed once the account exists
        if (configuredPassword.isBlank()) {
            log.warn("ADMIN_PASSWORD is not set: no admin account is created");
        } else if (DefaultAdmin.PASSWORD.equals(configuredPassword)) {
            log.error("ADMIN_PASSWORD is the public password of the local admin: no admin account is created");
        } else if (!validator.validateValue(User.class, "email", configuredEmail).isEmpty()) {
            log.error("ADMIN_EMAIL is not a valid email address: no admin account is created");
        } else {
            createAdmin(configuredEmail, configuredPassword);
        }
    }

    private void createAdmin(String email, String password) {
        User admin = new User();
        admin.setEmail(email);
        admin.setPassword(passwordEncoder.encode(password));
        admin.setFirstName("Admin1");
        admin.setLastName("Admin1");
        admin.setRole(UserRole.ADMIN);
        admin.setStatus("ACTIVE");
        admin.setProfilePicture("default.png");
        admin.setEmailVerified(true);   // SCRUM-43
        userRepository.save(admin);
        log.info("Admin account created");
    }
}
