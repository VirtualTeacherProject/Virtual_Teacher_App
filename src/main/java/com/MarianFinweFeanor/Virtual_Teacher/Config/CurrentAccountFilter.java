package com.MarianFinweFeanor.Virtual_Teacher.Config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Set;

/**
 * Audit issue 25: the session keeps the role and status from the login, so this reads them again
 * on every request. A changed role counts at once; a deactivated, locked or deleted account is
 * logged out (web requests go to the login page, API requests get 401 JSON). So is every session
 * from before a password change (audit issue 26).
 *
 * Added to the security filter chain in SecurityConfig, before authorisation, so it is not a bean
 * (and does not run in @WebMvcTest slices).
 */
public class CurrentAccountFilter extends OncePerRequestFilter {

    static final String MESSAGE = "You have been logged out. Please log in again.";

    private final UserDetailsService userDetailsService;

    public CurrentAccountFilter(UserDetailsService userDetailsService) {
        this.userDetailsService = userDetailsService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            chain.doFilter(request, response);
            return;
        }

        UserDetails account = loadUsableAccount(auth.getName());
        if (account == null || passwordChangedSinceLogin(auth, account)) {
            new SecurityContextLogoutHandler().logout(request, response, auth);   // ends the session
            refuse(request, response);
            return;
        }

        if (!Set.copyOf(account.getAuthorities()).equals(Set.copyOf(auth.getAuthorities()))) {
            var current = UsernamePasswordAuthenticationToken.authenticated(account, null, account.getAuthorities());
            current.setDetails(auth.getDetails());
            // a new context: the old one is shared with other requests of the same session
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(current);
            SecurityContextHolder.setContext(context);
        }
        chain.doFilter(request, response);
    }

    /** The account as it is in the database now, or null if it may not be used any more. */
    private UserDetails loadUsableAccount(String email) {
        try {
            UserDetails account = userDetailsService.loadUserByUsername(email);
            return account.isEnabled() && account.isAccountNonLocked() ? account : null;
        } catch (UsernameNotFoundException deleted) {
            return null;
        }
    }

    private static boolean passwordChangedSinceLogin(Authentication auth, UserDetails account) {
        return auth.getPrincipal() instanceof AccountDetails atLogin
                && account instanceof AccountDetails now
                && !now.hasSamePasswordAs(atLogin);
    }

    private static void refuse(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (path.startsWith("/api/")) {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write("{\"timestamp\":\"" + LocalDateTime.now()
                    + "\",\"status\":401,\"error\":\"Unauthorized\",\"message\":\"" + MESSAGE
                    + "\",\"path\":\"" + path.replace("\"", "") + "\"}");
            return;
        }
        response.sendRedirect(request.getContextPath() + "/login?ended");
    }
}
