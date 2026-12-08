package com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces;

import com.MarianFinweFeanor.Virtual_Teacher.Model.User;

/**
 * SCRUM-43: users verify their email address through a one-time link before
 * they can change anything in the app (enrol, submit, comment, rate, ...).
 */
public interface EmailVerificationService {

    /**
     * Creates a new verification token for the user (replacing earlier unused
     * ones) and emails the link. Returns false if the mail could not be sent;
     * the user can ask for a new link.
     */
    boolean sendVerification(User user);

    /**
     * Marks the token's user as verified.
     *
     * @throws IllegalArgumentException if the token is unknown, already used or expired
     */
    User verify(String token);

    /**
     * Sends a new link to a logged-in, unverified user.
     *
     * @throws IllegalStateException if the address is already verified, or a link
     *                               was sent less than a minute ago
     */
    boolean resend(String email);

    /** Admin fallback: marks the user as verified without a link. */
    void markVerified(Long userId);

    /** False only for an existing user who has not verified their address yet. */
    boolean isVerified(String email);
}
