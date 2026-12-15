package com.MarianFinweFeanor.Virtual_Teacher.Service;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Referral;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.ReferralRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.MailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** SCRUM-44: the invitation email and the "your friend joined" notice. */
@ExtendWith(MockitoExtension.class)
class ReferralMailerTest {

    @Mock private ReferralRepository referralRepository;
    @Mock private MailService mailService;

    private ReferralMailer mailer;
    private Referral referral;

    @BeforeEach
    void setUp() {
        mailer = new ReferralMailer(referralRepository, mailService, "https://vt.example.com/");

        User anna = new User();
        anna.setEmail("anna@test.com");
        anna.setFirstName("Anna");
        anna.setLastName("Smith");
        referral = new Referral();
        referral.setReferralId(5L);
        referral.setInviter(anna);
        referral.setInvitedEmail("fred@test.com");
        referral.setToken("abc123");
        referral.setCreatedAt(LocalDateTime.of(2026, 12, 14, 10, 0));
        referral.setExpiresAt(LocalDateTime.of(2026, 12, 21, 10, 0));
    }

    @Test
    void onInvited_shouldEmailTheFriendTheRegistrationLink() {
        referral.setMessage("Come learn Java with me!");
        when(referralRepository.findById(5L)).thenReturn(Optional.of(referral));
        when(mailService.send(anyString(), anyString(), anyString())).thenReturn(true);

        mailer.onInvited(new ReferralInvitedEvent(5L));

        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(mailService).send(eq("fred@test.com"), eq("Anna Smith invited you to Virtual Teacher"), text.capture());
        assertThat(text.getValue())
                .contains("Anna Smith (anna@test.com) invited you")
                .contains("https://vt.example.com/register?ref=abc123")
                .contains("valid until 2026-12-21")
                .contains("Message from Anna Smith:\nCome learn Java with me!")
                .contains("confirmed automatically");
    }

    @Test
    void buildInvitationText_withoutAMessage_shouldLeaveTheMessagePartOut() {
        assertThat(mailer.buildInvitationText(referral)).doesNotContain("Message from");
    }

    @Test
    void onInvited_shouldDoNothing_whenTheInvitationIsGone() {
        when(referralRepository.findById(5L)).thenReturn(Optional.empty());

        mailer.onInvited(new ReferralInvitedEvent(5L));

        verify(mailService, never()).send(any(), any(), any());
    }

    @Test
    void onInvited_shouldOnlyLog_whenSendingFails() {
        when(referralRepository.findById(5L)).thenReturn(Optional.of(referral));
        when(mailService.send(anyString(), anyString(), anyString())).thenReturn(false);

        assertThatCode(() -> mailer.onInvited(new ReferralInvitedEvent(5L))).doesNotThrowAnyException();
    }

    @Test
    void onInvited_shouldNotThrow_whenSomethingBreaks() {
        when(referralRepository.findById(5L)).thenThrow(new IllegalStateException("db down"));

        assertThatCode(() -> mailer.onInvited(new ReferralInvitedEvent(5L))).doesNotThrowAnyException();
    }

    @Test
    void onJoined_shouldTellTheInviter() {
        User fred = new User();
        fred.setEmail("fred@test.com");
        fred.setFirstName("Fred");
        fred.setLastName("Friend");
        referral.setJoinedUser(fred);
        referral.setJoinedAt(LocalDateTime.of(2026, 12, 15, 9, 0));
        when(referralRepository.findById(5L)).thenReturn(Optional.of(referral));
        when(mailService.send(anyString(), anyString(), anyString())).thenReturn(true);

        mailer.onJoined(new ReferralJoinedEvent(5L));

        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(mailService).send(eq("anna@test.com"), eq("Fred Friend joined Virtual Teacher"), text.capture());
        assertThat(text.getValue())
                .startsWith("Hello Anna Smith,")
                .contains("Fred Friend accepted your invitation")
                .contains("https://vt.example.com/referrals");
    }

    @Test
    void onJoined_shouldDoNothing_whenTheNewAccountIsGone() {
        when(referralRepository.findById(5L)).thenReturn(Optional.of(referral));   // no joinedUser

        mailer.onJoined(new ReferralJoinedEvent(5L));

        verify(mailService, never()).send(any(), any(), any());
    }

    @Test
    void onJoined_shouldNotThrow_whenSomethingBreaks() {
        when(referralRepository.findById(5L)).thenThrow(new IllegalStateException("db down"));

        assertThatCode(() -> mailer.onJoined(new ReferralJoinedEvent(5L))).doesNotThrowAnyException();
    }

    @Test
    void displayName_shouldFallBackToTheEmail_withoutAName() {
        referral.getInviter().setFirstName(null);
        referral.getInviter().setLastName(null);

        assertThat(mailer.buildInvitationText(referral)).contains("anna@test.com (anna@test.com) invited you");
    }
}
