package com.MarianFinweFeanor.Virtual_Teacher.Service;

import com.MarianFinweFeanor.Virtual_Teacher.Model.TokenPurpose;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Model.UserRole;
import com.MarianFinweFeanor.Virtual_Teacher.Model.UserToken;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserTokenRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.MailService;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** SCRUM-43: verification links, resending and the admin fallback. */
@ExtendWith(MockitoExtension.class)
class EmailVerificationServiceImplTest {

    private static final ZoneId ZONE = ZoneId.of("UTC");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 12, 0);

    @Mock private UserRepository userRepository;
    @Mock private UserTokenRepository tokenRepository;
    @Mock private MailService mailService;

    private EmailVerificationServiceImpl service;
    private User anna;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);
        service = new EmailVerificationServiceImpl(userRepository, tokenRepository, mailService,
                "http://example.test/", clock);

        anna = new User();
        anna.setUserId(7L);
        anna.setEmail("anna@test.com");
        anna.setFirstName("Anna");
        anna.setRole(UserRole.STUDENT);
        anna.setEmailVerified(false);
    }

    private UserToken token(String value, LocalDateTime createdAt) {
        UserToken token = new UserToken();
        token.setToken(value);
        token.setUser(anna);
        token.setPurpose(TokenPurpose.EMAIL_VERIFICATION);
        token.setCreatedAt(createdAt);
        token.setExpiresAt(createdAt.plus(EmailVerificationServiceImpl.TOKEN_VALIDITY));
        return token;
    }

    // --- sending ----------------------------------------------------------------

    @Test
    void sendVerification_shouldStoreANewToken_andEmailTheLink() {
        List<UserToken> earlier = List.of(token("old", NOW.minusHours(2)));
        when(tokenRepository.findByUser_UserIdAndPurpose(7L, TokenPurpose.EMAIL_VERIFICATION)).thenReturn(earlier);
        when(mailService.send(anyString(), anyString(), anyString())).thenReturn(true);

        assertTrue(service.sendVerification(anna));

        verify(tokenRepository).deleteAll(earlier);   // only the newest link works
        ArgumentCaptor<UserToken> saved = ArgumentCaptor.forClass(UserToken.class);
        verify(tokenRepository).save(saved.capture());
        UserToken token = saved.getValue();
        assertSame(anna, token.getUser());
        assertEquals(TokenPurpose.EMAIL_VERIFICATION, token.getPurpose());
        assertEquals(NOW, token.getCreatedAt());
        assertEquals(NOW.plusHours(24), token.getExpiresAt());
        assertEquals(43, token.getToken().length());
        assertTrue(token.getToken().matches("[A-Za-z0-9_-]+"));

        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(mailService).send(eq("anna@test.com"), eq("Confirm your email address"), text.capture());
        assertTrue(text.getValue().contains("http://example.test/verify-email?token=" + token.getToken()));
        assertTrue(text.getValue().startsWith("Hello Anna,"));
    }

    @Test
    void sendVerification_shouldCreateADifferentTokenEachTime() {
        when(tokenRepository.findByUser_UserIdAndPurpose(any(), any())).thenReturn(List.of());
        service.sendVerification(anna);
        service.sendVerification(anna);

        ArgumentCaptor<UserToken> saved = ArgumentCaptor.forClass(UserToken.class);
        verify(tokenRepository, times(2)).save(saved.capture());
        assertNotEquals(saved.getAllValues().get(0).getToken(), saved.getAllValues().get(1).getToken());
    }

    @Test
    void sendVerification_shouldReportFalse_whenTheMailCannotBeSent() {
        when(tokenRepository.findByUser_UserIdAndPurpose(any(), any())).thenReturn(List.of());
        when(mailService.send(anyString(), anyString(), anyString())).thenReturn(false);

        assertFalse(service.sendVerification(anna));
        verify(tokenRepository).save(any(UserToken.class));   // the user can still ask for a new link
    }

    // --- verifying ----------------------------------------------------------------

    @Test
    void verify_shouldMarkTheUserVerified_andUseUpTheToken() {
        UserToken token = token("abc", NOW.minusHours(1));
        when(tokenRepository.findByToken("abc")).thenReturn(Optional.of(token));
        when(userRepository.save(anna)).thenReturn(anna);

        User result = service.verify(" abc ");

        assertTrue(result.isEmailVerified());
        assertEquals(NOW, token.getUsedAt());
        verify(tokenRepository).save(token);
    }

    @Test
    void verify_shouldRefuseAnUnknownOrMissingToken() {
        when(tokenRepository.findByToken("nope")).thenReturn(Optional.empty());

        assertEquals(EmailVerificationServiceImpl.INVALID_LINK,
                assertThrows(IllegalArgumentException.class, () -> service.verify("nope")).getMessage());
        assertEquals(EmailVerificationServiceImpl.INVALID_LINK,
                assertThrows(IllegalArgumentException.class, () -> service.verify("  ")).getMessage());
        assertEquals(EmailVerificationServiceImpl.INVALID_LINK,
                assertThrows(IllegalArgumentException.class, () -> service.verify(null)).getMessage());
        verify(userRepository, never()).save(any());
    }

    @Test
    void verify_shouldRefuseAUsedToken() {
        UserToken token = token("abc", NOW.minusHours(1));
        token.setUsedAt(NOW.minusMinutes(5));
        when(tokenRepository.findByToken("abc")).thenReturn(Optional.of(token));

        assertEquals(EmailVerificationServiceImpl.USED_LINK,
                assertThrows(IllegalArgumentException.class, () -> service.verify("abc")).getMessage());
        verify(userRepository, never()).save(any());
    }

    @Test
    void verify_shouldRefuseAnExpiredToken_atExactly24Hours() {
        UserToken token = token("abc", NOW.minusHours(24));
        when(tokenRepository.findByToken("abc")).thenReturn(Optional.of(token));

        assertEquals(EmailVerificationServiceImpl.EXPIRED_LINK,
                assertThrows(IllegalArgumentException.class, () -> service.verify("abc")).getMessage());
        assertFalse(anna.isEmailVerified());
    }

    @Test
    void verify_shouldAcceptATokenJustBeforeItExpires() {
        UserToken token = token("abc", NOW.minusHours(24).plusSeconds(1));
        when(tokenRepository.findByToken("abc")).thenReturn(Optional.of(token));
        when(userRepository.save(anna)).thenReturn(anna);

        assertTrue(service.verify("abc").isEmailVerified());
    }

    // --- resending ----------------------------------------------------------------

    @Test
    void resend_shouldSendANewLink_whenTheLastOneIsAMinuteOld() {
        when(userRepository.findByEmail("anna@test.com")).thenReturn(Optional.of(anna));
        when(tokenRepository.findByUser_UserIdAndPurpose(7L, TokenPurpose.EMAIL_VERIFICATION))
                .thenReturn(List.of(token("old", NOW.minusMinutes(1))));
        when(mailService.send(anyString(), anyString(), anyString())).thenReturn(true);

        assertTrue(service.resend("anna@test.com"));
        verify(tokenRepository).save(any(UserToken.class));
    }

    @Test
    void resend_shouldRefuse_whenALinkWasSentLessThanAMinuteAgo() {
        when(userRepository.findByEmail("anna@test.com")).thenReturn(Optional.of(anna));
        when(tokenRepository.findByUser_UserIdAndPurpose(7L, TokenPurpose.EMAIL_VERIFICATION))
                .thenReturn(List.of(token("older", NOW.minusHours(3)), token("new", NOW.minusSeconds(30))));

        assertEquals(EmailVerificationServiceImpl.WAIT,
                assertThrows(IllegalStateException.class, () -> service.resend("anna@test.com")).getMessage());
        verifyNoInteractions(mailService);
    }

    @Test
    void resend_shouldRefuse_whenTheAddressIsAlreadyVerified() {
        anna.setEmailVerified(true);
        when(userRepository.findByEmail("anna@test.com")).thenReturn(Optional.of(anna));

        assertEquals(EmailVerificationServiceImpl.ALREADY_VERIFIED,
                assertThrows(IllegalStateException.class, () -> service.resend("anna@test.com")).getMessage());
        verifyNoInteractions(mailService);
    }

    @Test
    void resend_shouldFailForAnUnknownUser() {
        when(userRepository.findByEmail("ghost@test.com")).thenReturn(Optional.empty());
        assertThrows(EntityNotFoundException.class, () -> service.resend("ghost@test.com"));
    }

    // --- admin fallback and checks ---------------------------------------------

    @Test
    void markVerified_shouldVerifyTheUser_andDropTheirLinks() {
        List<UserToken> tokens = List.of(token("abc", NOW));
        when(userRepository.findById(7L)).thenReturn(Optional.of(anna));
        when(tokenRepository.findByUser_UserIdAndPurpose(7L, TokenPurpose.EMAIL_VERIFICATION)).thenReturn(tokens);

        service.markVerified(7L);

        assertTrue(anna.isEmailVerified());
        verify(userRepository).save(anna);
        verify(tokenRepository).deleteAll(tokens);
    }

    @Test
    void markVerified_shouldFailForAnUnknownUser() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());
        assertThrows(EntityNotFoundException.class, () -> service.markVerified(99L));
    }

    @Test
    void isVerified_shouldReadTheFlag_andTreatUnknownUsersAsVerified() {
        when(userRepository.findByEmail("anna@test.com")).thenReturn(Optional.of(anna));
        when(userRepository.findByEmail("ghost@test.com")).thenReturn(Optional.empty());

        assertFalse(service.isVerified("anna@test.com"));
        assertTrue(service.isVerified("ghost@test.com"));
        anna.setEmailVerified(true);
        assertTrue(service.isVerified("anna@test.com"));
    }

    @Test
    void newUser_shouldStartUnverified() {
        assertFalse(new User().isEmailVerified());
    }

    @Test
    void springConstructor_shouldWork_withABaseUrlWithoutTrailingSlash() {
        EmailVerificationServiceImpl springBuilt =
                new EmailVerificationServiceImpl(userRepository, tokenRepository, mailService, "http://x.test");
        when(tokenRepository.findByUser_UserIdAndPurpose(any(), any())).thenReturn(List.of());

        springBuilt.sendVerification(anna);

        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(mailService).send(anyString(), anyString(), text.capture());
        assertTrue(text.getValue().contains("http://x.test/verify-email?token="));
    }
}
