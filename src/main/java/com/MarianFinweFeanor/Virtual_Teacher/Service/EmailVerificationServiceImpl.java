package com.MarianFinweFeanor.Virtual_Teacher.Service;

import com.MarianFinweFeanor.Virtual_Teacher.Model.TokenPurpose;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Model.UserToken;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserTokenRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.EmailVerificationService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.MailService;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;

@Service
public class EmailVerificationServiceImpl implements EmailVerificationService {

    static final Duration TOKEN_VALIDITY = Duration.ofHours(24);
    static final Duration RESEND_WAIT = Duration.ofMinutes(1);

    static final String INVALID_LINK = "This verification link is not valid. Log in and ask for a new one.";
    static final String USED_LINK = "This verification link has already been used.";
    static final String EXPIRED_LINK = "This verification link has expired. Log in and ask for a new one.";
    static final String ALREADY_VERIFIED = "Your email address is already verified.";
    static final String WAIT = "A link was sent less than a minute ago. Please check your inbox or try again shortly.";

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final UserTokenRepository tokenRepository;
    private final MailService mailService;
    private final String baseUrl;
    private final Clock clock;

    @Autowired
    public EmailVerificationServiceImpl(UserRepository userRepository,
                                        UserTokenRepository tokenRepository,
                                        MailService mailService,
                                        @Value("${app.base-url:http://localhost:8080}") String baseUrl) {
        this(userRepository, tokenRepository, mailService, baseUrl, Clock.systemDefaultZone());
    }

    EmailVerificationServiceImpl(UserRepository userRepository,
                                 UserTokenRepository tokenRepository,
                                 MailService mailService,
                                 String baseUrl,
                                 Clock clock) {
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.mailService = mailService;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.clock = clock;
    }

    @Override
    @Transactional
    public boolean sendVerification(User user) {
        // Only the newest link works.
        tokenRepository.deleteAll(tokenRepository.findByUser_UserIdAndPurpose(
                user.getUserId(), TokenPurpose.EMAIL_VERIFICATION));

        LocalDateTime now = now();
        UserToken token = new UserToken();
        token.setToken(newTokenValue());
        token.setUser(user);
        token.setPurpose(TokenPurpose.EMAIL_VERIFICATION);
        token.setCreatedAt(now);
        token.setExpiresAt(now.plus(TOKEN_VALIDITY));
        tokenRepository.save(token);

        String link = baseUrl + "/verify-email?token=" + token.getToken();
        String text = "Hello " + user.getFirstName() + ",\n\n"
                + "Please confirm your email address for Virtual Teacher by opening this link:\n\n"
                + link + "\n\n"
                + "The link is valid for 24 hours. Until you confirm, you can log in and browse "
                + "courses, but you cannot enrol, submit work or post.\n\n"
                + "If you did not create an account, you can ignore this email.\n";
        return mailService.send(user.getEmail(), "Confirm your email address", text);
    }

    @Override
    @Transactional
    public User verify(String tokenValue) {
        if (tokenValue == null || tokenValue.isBlank()) {
            throw new IllegalArgumentException(INVALID_LINK);
        }
        UserToken token = tokenRepository.findByToken(tokenValue.trim())
                .filter(t -> t.getPurpose() == TokenPurpose.EMAIL_VERIFICATION)
                .orElseThrow(() -> new IllegalArgumentException(INVALID_LINK));
        if (token.isUsed()) {
            throw new IllegalArgumentException(USED_LINK);
        }
        LocalDateTime now = now();
        if (token.isExpired(now)) {
            throw new IllegalArgumentException(EXPIRED_LINK);
        }

        token.setUsedAt(now);
        tokenRepository.save(token);

        User user = token.getUser();
        user.setEmailVerified(true);
        return userRepository.save(user);
    }

    @Override
    @Transactional
    public boolean resend(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new EntityNotFoundException("User", "email", email));
        if (user.isEmailVerified()) {
            throw new IllegalStateException(ALREADY_VERIFIED);
        }

        List<UserToken> earlier = tokenRepository.findByUser_UserIdAndPurpose(
                user.getUserId(), TokenPurpose.EMAIL_VERIFICATION);
        LocalDateTime lastSent = earlier.stream()
                .map(UserToken::getCreatedAt)
                .max(Comparator.naturalOrder())
                .orElse(null);
        if (lastSent != null && now().isBefore(lastSent.plus(RESEND_WAIT))) {
            throw new IllegalStateException(WAIT);
        }
        return sendVerification(user);
    }

    @Override
    @Transactional
    public void markVerified(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User", userId));
        user.setEmailVerified(true);
        userRepository.save(user);
        tokenRepository.deleteAll(tokenRepository.findByUser_UserIdAndPurpose(
                userId, TokenPurpose.EMAIL_VERIFICATION));
    }

    @Override
    public boolean isVerified(String email) {
        return userRepository.findByEmail(email)
                .map(User::isEmailVerified)
                .orElse(true);
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private static String newTokenValue() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);   // 43 characters
    }
}
