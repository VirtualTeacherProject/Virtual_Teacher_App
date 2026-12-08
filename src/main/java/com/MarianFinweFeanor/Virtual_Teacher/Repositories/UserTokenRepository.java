package com.MarianFinweFeanor.Virtual_Teacher.Repositories;

import com.MarianFinweFeanor.Virtual_Teacher.Model.TokenPurpose;
import com.MarianFinweFeanor.Virtual_Teacher.Model.UserToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** SCRUM-43: one-time tokens sent by email. */
@Repository
public interface UserTokenRepository extends JpaRepository<UserToken, Long> {

    Optional<UserToken> findByToken(String token);

    List<UserToken> findByUser_UserIdAndPurpose(Long userId, TokenPurpose purpose);

    List<UserToken> findByUser_UserId(Long userId);
}
