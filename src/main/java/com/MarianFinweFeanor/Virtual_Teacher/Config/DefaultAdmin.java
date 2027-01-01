package com.MarianFinweFeanor.Virtual_Teacher.Config;

import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * The admin account for local development. Its values are public (they are in the repository),
 * so the "prod" profile neither creates it nor lets it log in (audit issue 24).
 */
@Component
public class DefaultAdmin {

    static final String EMAIL = "admin1@example.com";
    static final String PASSWORD = "Admin12345";

    private final Environment environment;
    private final PasswordEncoder passwordEncoder;

    public DefaultAdmin(Environment environment, PasswordEncoder passwordEncoder) {
        this.environment = environment;
        this.passwordEncoder = passwordEncoder;
    }

    boolean isProduction() {
        return environment.acceptsProfiles(Profiles.of("prod"));
    }

    /** True for the default account in production, for as long as it still has the public password. */
    boolean isLoginRefused(User user) {
        return isProduction()
                && EMAIL.equalsIgnoreCase(user.getEmail())
                && passwordEncoder.matches(PASSWORD, user.getPassword());
    }
}
