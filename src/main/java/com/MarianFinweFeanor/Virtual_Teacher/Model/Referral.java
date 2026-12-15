package com.MarianFinweFeanor.Virtual_Teacher.Model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * SCRUM-44: an invitation a user sent to a friend's email address. The friend
 * registers through /register?ref=&lt;token&gt;. Deleted with its inviter; if the
 * friend's account is deleted, only the link to it is cleared (SCRUM-15).
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "referrals")
public class Referral {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "referral_id")
    private Long referralId;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "inviter_id", nullable = false)
    private User inviter;

    /** Stored trimmed and in lower case. */
    @Column(name = "invited_email", nullable = false, length = 254)
    private String invitedEmail;

    @Column(name = "token", nullable = false, unique = true, length = 64)
    private String token;

    @Column(name = "message", length = 500)
    private String message;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @Column(name = "joined_at")
    private LocalDateTime joinedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "joined_user_id")
    private User joinedUser;

    public boolean isJoined() {
        return joinedAt != null;
    }

    public boolean isExpired(LocalDateTime now) {
        return !now.isBefore(expiresAt);
    }

    /** An invitation whose link can still be used to register. */
    public boolean isOpen(LocalDateTime now) {
        return !isJoined() && !isExpired(now);
    }

    public ReferralStatus statusAt(LocalDateTime now) {
        if (isJoined()) {
            return ReferralStatus.JOINED;
        }
        return isExpired(now) ? ReferralStatus.EXPIRED : ReferralStatus.SENT;
    }
}
