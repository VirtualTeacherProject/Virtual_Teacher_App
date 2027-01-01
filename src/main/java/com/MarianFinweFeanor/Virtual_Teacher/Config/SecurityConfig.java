package com.MarianFinweFeanor.Virtual_Teacher.Config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.builders.AuthenticationManagerBuilder;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.crypto.password.NoOpPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.EmailVerificationService;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;

import java.util.HashMap;
import java.util.Map;

import static org.springframework.security.web.util.matcher.AntPathRequestMatcher.antMatcher;


@Configuration
@EnableWebSecurity
@EnableMethodSecurity(prePostEnabled = true)
public class SecurityConfig {

    private CustomUserDetailsService userDetailsService;
    private final EmailVerificationService emailVerificationService;   // SCRUM-43


    @Autowired
    public SecurityConfig(CustomUserDetailsService userDetailsService,
                          EmailVerificationService emailVerificationService) {

        this.userDetailsService = userDetailsService;
        this.emailVerificationService = emailVerificationService;
    }



    // static: DefaultAdmin needs it while this class is still waiting for CustomUserDetailsService
    @Bean
    public static PasswordEncoder passwordEncoder() {
        String idForEncode = "bcrypt";
        Map<String, PasswordEncoder> encoders = new HashMap<>();
        encoders.put("bcrypt", new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder(12));
        encoders.put("noop", org.springframework.security.crypto.password.NoOpPasswordEncoder.getInstance());
        return new org.springframework.security.crypto.password.DelegatingPasswordEncoder(idForEncode, encoders);
    }


    @Bean
    public AuthenticationManager authenticationManager(HttpSecurity http) throws Exception {
        AuthenticationManagerBuilder auth =
                http.getSharedObject(AuthenticationManagerBuilder.class);
        auth.userDetailsService(userDetailsService)
                .passwordEncoder(passwordEncoder());
        return auth.build();
    }


    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http)
            throws Exception {
        return http
                // Audit issue 5: CSRF tokens on every web form (Thymeleaf adds them to th:action forms).
                // /api/** is exempt: its writes only take JSON bodies, PUT or DELETE and there is no CORS,
                // so another site cannot send them; revisit if that changes (docs/backlog-audit.md, issue 5).
                // The local-only H2 console posts its own forms without a token.
                .csrf(csrf -> csrf.ignoringRequestMatchers(
                        new AntPathRequestMatcher("/api/**"),
                        new AntPathRequestMatcher("/h2-console/**")))
                .authorizeHttpRequests(auth -> auth
                        // 1) Public: home, login, register, H2 console
                        .requestMatchers(
                                new AntPathRequestMatcher("/", "GET"),
                                new AntPathRequestMatcher("/login", "GET"),
                                new AntPathRequestMatcher("/home", "GET"),
                                new AntPathRequestMatcher("/register", "GET"),
                                // SCRUM-43: the link in the verification email works without logging in
                                new AntPathRequestMatcher("/verify-email", "GET"),
                                new AntPathRequestMatcher("/h2-console/**")
                        ).permitAll()

                        // 1b) Assignment submissions (list + file download) always need a login.
                        //     Must stay above the public GET /courses/** rule below.
                        .requestMatchers(
                                new AntPathRequestMatcher("/courses/*/lectures/*/assignments"),
                                new AntPathRequestMatcher("/courses/*/lectures/*/assignments/**")
                        ).authenticated()

                        // 1c) Attendance tracker (SCRUM-28): teachers/admins only, including GET.
                        //     Must stay above the public GET /courses/** rule below.
                        .requestMatchers(
                                new AntPathRequestMatcher("/courses/*/lectures/*/attendance"),
                                new AntPathRequestMatcher("/courses/*/lectures/*/attendance/**")
                        ).hasAnyRole("TEACHER", "ADMIN")

                        // 1d) Course progress page (SCRUM-51 part B): teachers/admins only.
                        //     Must stay above the public GET /courses/** rule below.
                        .requestMatchers(new AntPathRequestMatcher("/courses/*/progress"))
                        .hasAnyRole("TEACHER", "ADMIN")

                        // 1e) Course certificate (SCRUM-47): only the logged-in student's own.
                        //     Must stay above the public GET /courses/** rule below.
                        .requestMatchers(new AntPathRequestMatcher("/courses/*/certificate", "GET"))
                        .authenticated()

                        // 1f) Entrance exam (SCRUM-16): teachers/admins write it, logged-in users take it.
                        //     Must stay above the public GET /courses/** rule below.
                        .requestMatchers(
                                new AntPathRequestMatcher("/courses/*/exam/manage"),
                                new AntPathRequestMatcher("/courses/*/exam/manage/**")
                        ).hasAnyRole("TEACHER", "ADMIN")
                        .requestMatchers(new AntPathRequestMatcher("/courses/*/exam/**"))
                        .authenticated()

                        // 1g) Student groups (SCRUM-30): teachers/admins only, including GET.
                        //     Must stay above the public GET /courses/** rule below.
                        .requestMatchers(
                                new AntPathRequestMatcher("/courses/*/groups"),
                                new AntPathRequestMatcher("/courses/*/groups/**")
                        ).hasAnyRole("TEACHER", "ADMIN")

                        // 2) Public: browse courses & lectures (GET only)
                        .requestMatchers(
                                new AntPathRequestMatcher("/courses", "GET"),
                                new AntPathRequestMatcher("/courses/**", "GET"),
                                new AntPathRequestMatcher("/courses/*/lectures", "GET"),
                                new AntPathRequestMatcher("/courses/*/lectures/**", "GET")
                        ).permitAll()

                        // 3) Public: user registration POST
                        .requestMatchers(
                                new AntPathRequestMatcher("/api/users", "POST"),
                                new AntPathRequestMatcher("/register", "POST")
                        ).permitAll()

                        // 4) Teacher/admin course and lecture management
                        .requestMatchers(
                                new AntPathRequestMatcher("/courses/add", "GET"),
                                new AntPathRequestMatcher("/courses/add", "POST"),
                                new AntPathRequestMatcher("/courses/*/edit", "GET"),
                                new AntPathRequestMatcher("/courses/*/edit", "POST"),
                                new AntPathRequestMatcher("/courses/*/publish", "POST"),
                                // SCRUM-48: prerequisite courses
                                new AntPathRequestMatcher("/courses/*/prerequisites", "POST"),
                                new AntPathRequestMatcher("/courses/*/prerequisites/**", "POST"),
                                // SCRUM-37: who is an assistant teacher
                                new AntPathRequestMatcher("/courses/*/students/*/assistant", "POST")
                        ).hasAnyRole("TEACHER", "ADMIN")

                        // 4b) Course content. Open to students because an assistant teacher (SCRUM-37) is
                        //     one; CourseAccessService.ensureCanEditCourseContent refuses everyone else.
                        .requestMatchers(
                                new AntPathRequestMatcher("/courses/*/lectures/add-lecture", "GET"),
                                new AntPathRequestMatcher("/courses/*/lectures/add-lecture", "POST"),
                                new AntPathRequestMatcher("/courses/*/lectures/*/edit", "GET"),
                                new AntPathRequestMatcher("/courses/*/lectures/*/edit", "POST"),
                                // SCRUM-51 part B: lecture order
                                new AntPathRequestMatcher("/courses/*/lectures/*/move", "POST"),
                                // SCRUM-34: managing additional course resources
                                new AntPathRequestMatcher("/courses/*/resources", "POST"),
                                new AntPathRequestMatcher("/courses/*/resources/**", "POST")
                        ).hasAnyRole("STUDENT", "TEACHER", "ADMIN")

                        // 5) only teachers/admins can see list of enrolled students
                        .requestMatchers(new AntPathRequestMatcher("/courses/*/students", "GET"))
                        .hasAnyRole("TEACHER","ADMIN")

                        // 5b) Student search (SCRUM-6): teachers/admins only
                        .requestMatchers(
                                new AntPathRequestMatcher("/students"),
                                new AntPathRequestMatcher("/students/**")
                        ).hasAnyRole("TEACHER", "ADMIN")

                        // 5c) Tutoring times (SCRUM-32): a teacher manages their own. The profile page
                        //     that shows them, /teachers/{id}, falls under "everything else needs login".
                        .requestMatchers(
                                new AntPathRequestMatcher("/profile/tutoring"),
                                new AntPathRequestMatcher("/profile/tutoring/**")
                        ).hasRole("TEACHER")

                        // 6) Authenticated (STUDENT/TEACHER/ADMIN): enroll & submit
                        .requestMatchers(
                                new AntPathRequestMatcher("/courses/*/enroll", "POST"),
                                new AntPathRequestMatcher("/courses/*/lectures/*/assignments", "POST"),
                                // SCRUM-51 part B: mark a lecture as finished
                                new AntPathRequestMatcher("/courses/*/lectures/*/finish", "POST")

                        ).hasAnyRole("STUDENT","TEACHER","ADMIN")

                        // 6a) Resource requests (SCRUM-35) are written by students only,
                        //     and answered by the student they are assigned to (SCRUM-36)
                        .requestMatchers(
                                new AntPathRequestMatcher("/courses/*/resource-requests", "POST"),
                                new AntPathRequestMatcher("/courses/*/resource-requests/*/response", "POST")
                        ).hasRole("STUDENT")

                        // 6a') Teachers and admins manage requests (SCRUM-36)
                        .requestMatchers(
                                new AntPathRequestMatcher("/courses/*/resource-requests/*/status", "POST"),
                                new AntPathRequestMatcher("/courses/*/resource-requests/*/assign", "POST")
                        ).hasAnyRole("TEACHER", "ADMIN")

                        // 6b) REST API: lectures carry video URLs (SCRUM-10), so the whole
                        //     lecture API is teacher/admin only; same for course writes.
                        //     Deleting users over the API is admin only.
                        .requestMatchers(
                                new AntPathRequestMatcher("/api/lectures"),
                                new AntPathRequestMatcher("/api/lectures/**"),
                                new AntPathRequestMatcher("/api/courses", "POST"),
                                new AntPathRequestMatcher("/api/courses/**", "PUT"),
                                new AntPathRequestMatcher("/api/courses/**", "DELETE")
                        ).hasAnyRole("TEACHER", "ADMIN")

                        .requestMatchers(
                                new AntPathRequestMatcher("/api/users/**", "DELETE")
                        ).hasRole("ADMIN")

                        // 6b2) Audit issue 18: a course's enrolled students over the API;
                        //      the controller also checks it is the caller's own course.
                        .requestMatchers(new AntPathRequestMatcher("/api/courses/*/students", "GET"))
                        .hasAnyRole("TEACHER", "ADMIN")

                        // 6c) Listing/searching users over the API (SCRUM-19) is not for students.
                        .requestMatchers(
                                new AntPathRequestMatcher("/api/users", "GET"),
                                new AntPathRequestMatcher("/api/users/**", "GET")
                        ).hasAnyRole("TEACHER", "ADMIN")

                        // 7) Secure all other API endpoints
                        .requestMatchers(new AntPathRequestMatcher("/api/**")).authenticated()




                        //8) Admin Panel features
                        .requestMatchers(
                                new AntPathRequestMatcher("/admin/**"))

                        .hasRole("ADMIN")   // or hasAuthority("ADMIN")


                        .requestMatchers(
                                new AntPathRequestMatcher("/"),
                                new AntPathRequestMatcher("/register"),
                                new AntPathRequestMatcher("/login"),
                                new AntPathRequestMatcher("/css/**"),
                                new AntPathRequestMatcher("/js/**")
                        )
                        .permitAll()

                        //9) Swagger - OpenApi
                        .requestMatchers(
                                new AntPathRequestMatcher("/swagger-ui.html"),
                                new AntPathRequestMatcher("/swagger-ui/**"),
                                new AntPathRequestMatcher("/v3/api-docs/**")
                        )
                        .permitAll()

                        // 9) Everything else (e.g. /home, /profile) needs login
                        .anyRequest().authenticated()
                )
                .formLogin(login -> login
                        .loginPage("/login")
                        .defaultSuccessUrl("/home", true)
                        .permitAll()
                )
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .logoutSuccessUrl("/")
                        .permitAll()
                )
                .headers(headers -> headers.frameOptions(frame -> frame.disable())) // required for H2 console
                // Audit issue 25: role and status as they are now, before any rule is checked
                .addFilterBefore(new CurrentAccountFilter(userDetailsService), AnonymousAuthenticationFilter.class)
                // SCRUM-43: unverified users cannot change anything
                .addFilterAfter(new EmailVerificationFilter(emailVerificationService), AuthorizationFilter.class)
                .build();
    }

}


