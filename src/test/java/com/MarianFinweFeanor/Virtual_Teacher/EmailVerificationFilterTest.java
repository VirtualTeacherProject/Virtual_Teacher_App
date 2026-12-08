package com.MarianFinweFeanor.Virtual_Teacher;

import com.MarianFinweFeanor.Virtual_Teacher.Config.EmailVerificationFilter;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.EmailVerificationService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** SCRUM-43: unverified users cannot change anything. */
class EmailVerificationFilterTest {

    private EmailVerificationService service;
    private EmailVerificationFilter filter;
    private FilterChain chain;
    private MockHttpServletResponse response;

    @BeforeEach
    void setUp() {
        service = mock(EmailVerificationService.class);
        when(service.isVerified("new@test.com")).thenReturn(false);
        when(service.isVerified("ok@test.com")).thenReturn(true);
        filter = new EmailVerificationFilter(service);
        chain = mock(FilterChain.class);
        response = new MockHttpServletResponse();
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static void loggedInAs(String email) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                email, null, AuthorityUtils.createAuthorityList("ROLE_STUDENT")));
    }

    private void run(String method, String path) throws Exception {
        filter.doFilter(new MockHttpServletRequest(method, path), response, chain);
    }

    private void assertPassed() throws Exception {
        verify(chain).doFilter(any(), any());
    }

    @Test
    void unverifiedUser_shouldBeSentToTheVerifyPage_whenPostingAForm() throws Exception {
        loggedInAs("new@test.com");
        run("POST", "/courses/1/enroll");

        verify(chain, never()).doFilter(any(), any());
        assertThat(response.getRedirectedUrl()).isEqualTo("/verify-email?required");
    }

    @Test
    void unverifiedUser_shouldGet403Json_fromTheApi() throws Exception {
        loggedInAs("new@test.com");
        run("PUT", "/api/courses/1");

        verify(chain, never()).doFilter(any(), any());
        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentType()).startsWith("application/json");
        assertThat(response.getContentAsString())
                .contains("\"status\":403")
                .contains("Please verify your email address")
                .contains("\"path\":\"/api/courses/1\"");
    }

    @Test
    void unverifiedUser_shouldStillBrowse() throws Exception {
        loggedInAs("new@test.com");
        run("GET", "/courses/1");
        assertPassed();
        verifyNoInteractions(service);
    }

    @Test
    void unverifiedUser_shouldStillLogOut_andAskForANewLink() throws Exception {
        loggedInAs("new@test.com");
        run("POST", "/logout");
        run("POST", "/verify-email/resend");
        verify(chain, times(2)).doFilter(any(), any());
    }

    @Test
    void verifiedUser_shouldPass() throws Exception {
        loggedInAs("ok@test.com");
        run("POST", "/courses/1/enroll");
        assertPassed();
    }

    @Test
    void anonymousVisitor_shouldPass_soLoginAndRegistrationWork() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken(
                "key", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
        run("POST", "/register");
        assertPassed();
        verifyNoInteractions(service);
    }

    @Test
    void noAuthentication_shouldPass() throws Exception {
        run("POST", "/api/users");
        assertPassed();
    }

    @Test
    void contextPath_shouldBeIgnoredWhenMatchingPaths() throws Exception {
        loggedInAs("new@test.com");
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/app/api/lectures");
        request.setContextPath("/app");
        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(403);
    }
}
