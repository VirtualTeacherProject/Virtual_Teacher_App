package com.MarianFinweFeanor.Virtual_Teacher.Config;

import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.EmailVerificationService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Set;

/**
 * SCRUM-43: users who have not verified their email can log in and browse,
 * but cannot perform transactions. Every request that changes something
 * (anything but GET/HEAD/OPTIONS) from such a user is stopped here: web
 * requests are sent to /verify-email, API requests get 403 JSON.
 *
 * Added to the security filter chain in SecurityConfig, after authorisation,
 * so it is not a bean (and does not run in @WebMvcTest slices).
 */
public class EmailVerificationFilter extends OncePerRequestFilter {

    static final String MESSAGE = "Please verify your email address before making changes.";

    private static final Set<String> READ_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

    /** What an unverified user may still post: logging out and asking for a new link. */
    private static final Set<String> ALLOWED_PATHS = Set.of("/logout", "/login", "/verify-email/resend");

    private final EmailVerificationService emailVerificationService;

    public EmailVerificationFilter(EmailVerificationService emailVerificationService) {
        this.emailVerificationService = emailVerificationService;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return READ_METHODS.contains(request.getMethod().toUpperCase())
                || ALLOWED_PATHS.contains(pathOf(request));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean loggedIn = auth != null && auth.isAuthenticated()
                && !(auth instanceof AnonymousAuthenticationToken);

        if (!loggedIn || emailVerificationService.isVerified(auth.getName())) {
            chain.doFilter(request, response);
            return;
        }

        String path = pathOf(request);
        if (path.startsWith("/api/")) {
            response.setStatus(HttpStatus.FORBIDDEN.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write("{\"timestamp\":\"" + LocalDateTime.now()
                    + "\",\"status\":403,\"error\":\"Forbidden\",\"message\":\"" + MESSAGE
                    + "\",\"path\":\"" + path.replace("\"", "") + "\"}");
            return;
        }
        response.sendRedirect(request.getContextPath() + "/verify-email?required");
    }

    private static String pathOf(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String context = request.getContextPath();
        return context != null && !context.isEmpty() && uri.startsWith(context)
                ? uri.substring(context.length())
                : uri;
    }
}
