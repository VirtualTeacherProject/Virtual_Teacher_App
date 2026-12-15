package com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Referral;
import com.MarianFinweFeanor.Virtual_Teacher.Model.ReferralStatus;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;

import java.util.List;
import java.util.Optional;

/** SCRUM-44: refer a friend through an emailed registration link. */
public interface ReferralService {

    /**
     * Saves an invitation from the logged-in user to {@code friendEmail} and emails
     * the registration link after commit.
     *
     * @throws IllegalArgumentException for an invalid address, the inviter's own address,
     *                                  an address that already has an account or a too long message
     * @throws IllegalStateException    if the inviter is not verified, already invited this
     *                                  address in the last 24 hours, or reached the daily limit
     */
    Referral invite(String inviterEmail, String friendEmail, String message);

    /** The user's invitations, newest first. */
    List<Referral> getReferralsOf(String inviterEmail);

    /** How many more invitations the user can send now. */
    int invitesLeft(String inviterEmail);

    /** The invitation with this token, if its link can still be used. */
    Optional<Referral> findOpenInvite(String token);

    /** Records that {@code newUser} registered through the invitation and tells the inviter. */
    void markJoined(Referral referral, User newUser);

    ReferralStatus statusOf(Referral referral);
}
