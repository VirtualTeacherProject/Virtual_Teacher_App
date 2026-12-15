package com.MarianFinweFeanor.Virtual_Teacher.Repositories;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Referral;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** SCRUM-44: "refer a friend" invitations. */
@Repository
public interface ReferralRepository extends JpaRepository<Referral, Long> {

    /** Loads the inviter too: the register page shows who sent the invitation. */
    @EntityGraph(attributePaths = "inviter")
    Optional<Referral> findByToken(String token);

    List<Referral> findByInviter_UserIdOrderByCreatedAtDesc(Long inviterId);

    Optional<Referral> findFirstByInviter_UserIdAndInvitedEmailOrderByCreatedAtDesc(Long inviterId, String invitedEmail);

    long countByInviter_UserIdAndCreatedAtAfter(Long inviterId, LocalDateTime since);

    List<Referral> findByInviter_UserId(Long inviterId);

    List<Referral> findByJoinedUser_UserId(Long userId);
}
