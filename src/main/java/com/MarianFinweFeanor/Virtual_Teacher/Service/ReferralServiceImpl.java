package com.MarianFinweFeanor.Virtual_Teacher.Service;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Referral;
import com.MarianFinweFeanor.Virtual_Teacher.Model.ReferralStatus;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.ReferralRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.ReferralService;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * SCRUM-44: invitations are separate from user_tokens because the friend has no
 * account yet. The email goes out after commit (ReferralMailer). Depends only on
 * repositories, so UserServiceImpl can use it during registration without a cycle.
 */
@Service
public class ReferralServiceImpl implements ReferralService {

    static final Duration LINK_VALIDITY = Duration.ofDays(7);
    static final Duration REINVITE_WAIT = Duration.ofHours(24);
    static final Duration LIMIT_WINDOW = Duration.ofHours(24);
    static final int MAX_INVITES_PER_DAY = 10;
    static final int MAX_MESSAGE_LENGTH = 500;
    static final int MAX_EMAIL_LENGTH = 254;

    static final String INVALID_EMAIL = "Please enter a valid email address.";
    static final String OWN_EMAIL = "You cannot invite yourself.";
    static final String ALREADY_MEMBER = "%s already has an account on Virtual Teacher.";
    static final String MESSAGE_TOO_LONG = "The message can be at most " + MAX_MESSAGE_LENGTH + " characters.";
    static final String NOT_VERIFIED = "Please verify your email address before inviting friends.";
    static final String ALREADY_INVITED = "You already invited %s in the last 24 hours.";
    static final String LIMIT_REACHED = "You can send at most " + MAX_INVITES_PER_DAY
            + " invitations in 24 hours. Please try again later.";

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ReferralRepository referralRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    @Autowired
    public ReferralServiceImpl(ReferralRepository referralRepository,
                               UserRepository userRepository,
                               ApplicationEventPublisher eventPublisher) {
        this(referralRepository, userRepository, eventPublisher, Clock.systemDefaultZone());
    }

    ReferralServiceImpl(ReferralRepository referralRepository,
                        UserRepository userRepository,
                        ApplicationEventPublisher eventPublisher,
                        Clock clock) {
        this.referralRepository = referralRepository;
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Referral invite(String inviterEmail, String friendEmail, String message) {
        User inviter = findUser(inviterEmail);
        if (!inviter.isEmailVerified()) {
            throw new IllegalStateException(NOT_VERIFIED);
        }

        String email = normalizeEmail(friendEmail);
        if (email == null || email.length() > MAX_EMAIL_LENGTH || !EMAIL.matcher(email).matches()) {
            throw new IllegalArgumentException(INVALID_EMAIL);
        }
        if (email.equalsIgnoreCase(inviter.getEmail())) {
            throw new IllegalArgumentException(OWN_EMAIL);
        }
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new IllegalArgumentException(String.format(ALREADY_MEMBER, email));
        }
        String text = message == null || message.isBlank() ? null : message.trim();
        if (text != null && text.length() > MAX_MESSAGE_LENGTH) {
            throw new IllegalArgumentException(MESSAGE_TOO_LONG);
        }

        LocalDateTime now = now();
        Optional<Referral> earlier = referralRepository
                .findFirstByInviter_UserIdAndInvitedEmailOrderByCreatedAtDesc(inviter.getUserId(), email);
        if (earlier.isPresent() && now.isBefore(earlier.get().getCreatedAt().plus(REINVITE_WAIT))) {
            throw new IllegalStateException(String.format(ALREADY_INVITED, email));
        }
        if (invitesSentSince(inviter, now) >= MAX_INVITES_PER_DAY) {
            throw new IllegalStateException(LIMIT_REACHED);
        }

        // Inviting the same address again replaces the old link.
        Referral referral = earlier.filter(r -> !r.isJoined()).orElseGet(Referral::new);
        referral.setInviter(inviter);
        referral.setInvitedEmail(email);
        referral.setToken(newTokenValue());
        referral.setMessage(text);
        referral.setCreatedAt(now);
        referral.setExpiresAt(now.plus(LINK_VALIDITY));
        Referral saved = referralRepository.save(referral);

        eventPublisher.publishEvent(new ReferralInvitedEvent(saved.getReferralId()));
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Referral> getReferralsOf(String inviterEmail) {
        return referralRepository.findByInviter_UserIdOrderByCreatedAtDesc(findUser(inviterEmail).getUserId());
    }

    @Override
    @Transactional(readOnly = true)
    public int invitesLeft(String inviterEmail) {
        long sent = invitesSentSince(findUser(inviterEmail), now());
        return (int) Math.max(0, MAX_INVITES_PER_DAY - sent);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Referral> findOpenInvite(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        LocalDateTime now = now();
        return referralRepository.findByToken(token.trim()).filter(r -> r.isOpen(now));
    }

    @Override
    @Transactional
    public void markJoined(Referral referral, User newUser) {
        referral.setJoinedUser(newUser);
        referral.setJoinedAt(now());
        Referral saved = referralRepository.save(referral);
        eventPublisher.publishEvent(new ReferralJoinedEvent(saved.getReferralId()));
    }

    @Override
    public ReferralStatus statusOf(Referral referral) {
        return referral.statusAt(now());
    }

    private long invitesSentSince(User inviter, LocalDateTime now) {
        return referralRepository.countByInviter_UserIdAndCreatedAtAfter(
                inviter.getUserId(), now.minus(LIMIT_WINDOW));
    }

    private User findUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new EntityNotFoundException("User", "email", email));
    }

    static String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        return email.trim().toLowerCase(Locale.ROOT);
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
