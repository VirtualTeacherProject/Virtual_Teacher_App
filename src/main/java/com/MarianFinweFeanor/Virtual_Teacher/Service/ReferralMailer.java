package com.MarianFinweFeanor.Virtual_Teacher.Service;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Referral;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.ReferralRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.MailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.format.DateTimeFormatter;
import java.util.Optional;

/**
 * SCRUM-44: emails the invitation to the friend, and tells the inviter when the
 * friend has joined. Like SCRUM-46, runs after commit and in the background;
 * failures are only logged.
 */
@Component
public class ReferralMailer {

    private static final Logger log = LoggerFactory.getLogger(ReferralMailer.class);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final ReferralRepository referralRepository;
    private final MailService mailService;
    private final String baseUrl;

    public ReferralMailer(ReferralRepository referralRepository,
                          MailService mailService,
                          @Value("${app.base-url:http://localhost:8080}") String baseUrl) {
        this.referralRepository = referralRepository;
        this.mailService = mailService;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void onInvited(ReferralInvitedEvent event) {
        try {
            Optional<Referral> referral = referralRepository.findById(event.referralId());
            if (referral.isEmpty()) {
                log.warn("Invitation {} not sent: it no longer exists", event.referralId());
                return;
            }
            Referral r = referral.get();
            String subject = displayName(r.getInviter()) + " invited you to Virtual Teacher";
            if (!mailService.send(r.getInvitedEmail(), subject, buildInvitationText(r))) {
                log.warn("Invitation {} could not be sent to {}", r.getReferralId(), r.getInvitedEmail());
            }
        } catch (RuntimeException e) {
            log.warn("Invitation {} failed: {}", event.referralId(), e.getMessage());
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void onJoined(ReferralJoinedEvent event) {
        try {
            Optional<Referral> referral = referralRepository.findById(event.referralId());
            if (referral.isEmpty() || referral.get().getJoinedUser() == null) {
                log.warn("Joined notice for invitation {} not sent: it or the new account no longer exists",
                        event.referralId());
                return;
            }
            Referral r = referral.get();
            User friend = r.getJoinedUser();
            String subject = displayName(friend) + " joined Virtual Teacher";
            if (!mailService.send(r.getInviter().getEmail(), subject, buildJoinedText(r))) {
                log.warn("Joined notice for invitation {} could not be sent to {}",
                        r.getReferralId(), r.getInviter().getEmail());
            }
        } catch (RuntimeException e) {
            log.warn("Joined notice for invitation {} failed: {}", event.referralId(), e.getMessage());
        }
    }

    String buildInvitationText(Referral r) {
        String inviter = displayName(r.getInviter());
        StringBuilder sb = new StringBuilder();
        sb.append("Hello,\n\n")
          .append(inviter).append(" (").append(r.getInviter().getEmail()).append(")")
          .append(" invited you to join Virtual Teacher, where you can take online courses ")
          .append("and teach your own.\n\n");
        if (r.getMessage() != null && !r.getMessage().isBlank()) {
            sb.append("Message from ").append(inviter).append(":\n")
              .append(r.getMessage()).append("\n\n");
        }
        sb.append("Create your account here:\n\n")
          .append(baseUrl).append("/register?ref=").append(r.getToken()).append("\n\n")
          .append("The link is valid until ").append(DATE.format(r.getExpiresAt()))
          .append(". If you register with this email address, it is confirmed automatically.\n\n")
          .append("If you do not know ").append(inviter).append(", you can ignore this email.\n");
        return sb.toString();
    }

    String buildJoinedText(Referral r) {
        User friend = r.getJoinedUser();
        return "Hello " + displayName(r.getInviter()) + ",\n\n"
                + displayName(friend) + " accepted your invitation and joined Virtual Teacher.\n\n"
                + "Your invitations: " + baseUrl + "/referrals\n\n"
                + "Thank you for spreading the word!\nVirtual Teacher\n";
    }

    private static String displayName(User user) {
        String name = (orEmpty(user.getFirstName()) + " " + orEmpty(user.getLastName())).trim();
        return name.isEmpty() ? user.getEmail() : name;
    }

    private static String orEmpty(String s) { return s == null ? "" : s; }
}
