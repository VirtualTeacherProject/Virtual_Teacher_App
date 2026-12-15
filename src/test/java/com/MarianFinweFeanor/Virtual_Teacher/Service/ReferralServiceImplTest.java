package com.MarianFinweFeanor.Virtual_Teacher.Service;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Referral;
import com.MarianFinweFeanor.Virtual_Teacher.Model.ReferralStatus;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.ReferralRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** SCRUM-44: refer a friend. */
@ExtendWith(MockitoExtension.class)
class ReferralServiceImplTest {

    private static final ZoneId ZONE = ZoneId.of("UTC");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 12, 0);

    @Mock private ReferralRepository referralRepository;
    @Mock private UserRepository userRepository;
    @Mock private ApplicationEventPublisher eventPublisher;

    private ReferralServiceImpl service;
    private User anna;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);
        service = new ReferralServiceImpl(referralRepository, userRepository, eventPublisher, clock);

        anna = new User();
        anna.setUserId(1L);
        anna.setEmail("anna@test.com");
        anna.setEmailVerified(true);
        lenient().when(userRepository.findByEmail("anna@test.com")).thenReturn(Optional.of(anna));
        lenient().when(referralRepository.save(any(Referral.class))).thenAnswer(inv -> {
            Referral r = inv.getArgument(0);
            if (r.getReferralId() == null) r.setReferralId(99L);
            return r;
        });
    }

    private Referral earlier(String email, LocalDateTime createdAt) {
        Referral r = new Referral();
        r.setReferralId(7L);
        r.setInviter(anna);
        r.setInvitedEmail(email);
        r.setToken("old-token");
        r.setCreatedAt(createdAt);
        r.setExpiresAt(createdAt.plusDays(7));
        return r;
    }

    // --- invite -------------------------------------------------------------------

    @Test
    void invite_shouldSaveANormalisedInvitationValidFor7Days_andPublishAnEvent() {
        Referral saved = service.invite("anna@test.com", "  Fred@Test.COM ", "  Join me!  ");

        assertThat(saved.getInviter()).isSameAs(anna);
        assertThat(saved.getInvitedEmail()).isEqualTo("fred@test.com");
        assertThat(saved.getMessage()).isEqualTo("Join me!");
        assertThat(saved.getToken()).hasSize(43);
        assertThat(saved.getCreatedAt()).isEqualTo(NOW);
        assertThat(saved.getExpiresAt()).isEqualTo(NOW.plusDays(7));
        assertThat(saved.isJoined()).isFalse();
        ArgumentCaptor<ReferralInvitedEvent> event = ArgumentCaptor.forClass(ReferralInvitedEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertThat(event.getValue().referralId()).isEqualTo(99L);
    }

    @Test
    void invite_shouldStoreABlankMessageAsNone() {
        assertThat(service.invite("anna@test.com", "fred@test.com", "   ").getMessage()).isNull();
        assertThat(service.invite("anna@test.com", "gina@test.com", null).getMessage()).isNull();
    }

    @Test
    void invite_shouldGiveEveryInvitationItsOwnToken() {
        String first = service.invite("anna@test.com", "fred@test.com", null).getToken();
        String second = service.invite("anna@test.com", "gina@test.com", null).getToken();

        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void invite_shouldRefuseAnUnverifiedInviter() {
        anna.setEmailVerified(false);

        assertThatThrownBy(() -> service.invite("anna@test.com", "fred@test.com", null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(ReferralServiceImpl.NOT_VERIFIED);
        verify(referralRepository, never()).save(any());
    }

    @Test
    void invite_shouldRefuseAnUnknownInviter() {
        when(userRepository.findByEmail("ghost@test.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.invite("ghost@test.com", "fred@test.com", null))
                .isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void invite_shouldRefuseInvalidAddresses() {
        for (String bad : new String[]{null, "", "   ", "fred", "fred@", "fred@test", "a b@test.com",
                "x".repeat(250) + "@t.com"}) {
            assertThatThrownBy(() -> service.invite("anna@test.com", bad, null))
                    .as(String.valueOf(bad))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage(ReferralServiceImpl.INVALID_EMAIL);
        }
        verify(referralRepository, never()).save(any());
    }

    @Test
    void invite_shouldRefuseTheInvitersOwnAddress() {
        assertThatThrownBy(() -> service.invite("anna@test.com", "ANNA@test.com", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(ReferralServiceImpl.OWN_EMAIL);
    }

    @Test
    void invite_shouldRefuseAnAddressThatAlreadyHasAnAccount() {
        when(userRepository.existsByEmailIgnoreCase("boris@test.com")).thenReturn(true);

        assertThatThrownBy(() -> service.invite("anna@test.com", "Boris@test.com", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("boris@test.com already has an account on Virtual Teacher.");
        verify(referralRepository, never()).save(any());
    }

    @Test
    void invite_shouldRefuseATooLongMessage() {
        String message = "x".repeat(ReferralServiceImpl.MAX_MESSAGE_LENGTH + 1);

        assertThatThrownBy(() -> service.invite("anna@test.com", "fred@test.com", message))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(ReferralServiceImpl.MESSAGE_TOO_LONG);
    }

    @Test
    void invite_shouldAcceptAMessageOfExactlyTheMaximumLength() {
        String message = "x".repeat(ReferralServiceImpl.MAX_MESSAGE_LENGTH);

        assertThat(service.invite("anna@test.com", "fred@test.com", message).getMessage()).isEqualTo(message);
    }

    @Test
    void invite_shouldRefuseTheSameAddressAgainWithin24Hours() {
        when(referralRepository.findFirstByInviter_UserIdAndInvitedEmailOrderByCreatedAtDesc(1L, "fred@test.com"))
                .thenReturn(Optional.of(earlier("fred@test.com", NOW.minusHours(23))));

        assertThatThrownBy(() -> service.invite("anna@test.com", "fred@test.com", null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("You already invited fred@test.com in the last 24 hours.");
        verify(referralRepository, never()).save(any());
    }

    @Test
    void invite_shouldReplaceTheOldLink_whenTheSameAddressIsInvitedAfter24Hours() {
        Referral old = earlier("fred@test.com", NOW.minusDays(3));
        when(referralRepository.findFirstByInviter_UserIdAndInvitedEmailOrderByCreatedAtDesc(1L, "fred@test.com"))
                .thenReturn(Optional.of(old));

        Referral saved = service.invite("anna@test.com", "fred@test.com", "Second try");

        assertThat(saved).isSameAs(old);                       // same row, so the old link stops working
        assertThat(saved.getReferralId()).isEqualTo(7L);
        assertThat(saved.getToken()).isNotEqualTo("old-token");
        assertThat(saved.getCreatedAt()).isEqualTo(NOW);
        assertThat(saved.getExpiresAt()).isEqualTo(NOW.plusDays(7));
        assertThat(saved.getMessage()).isEqualTo("Second try");
    }

    @Test
    void invite_shouldCreateANewInvitation_whenTheEarlierOneWasJoinedByAnAccountDeletedSince() {
        Referral old = earlier("fred@test.com", NOW.minusDays(30));
        old.setJoinedAt(NOW.minusDays(29));   // joined_user cleared when that account was deleted
        when(referralRepository.findFirstByInviter_UserIdAndInvitedEmailOrderByCreatedAtDesc(1L, "fred@test.com"))
                .thenReturn(Optional.of(old));

        Referral saved = service.invite("anna@test.com", "fred@test.com", null);

        assertThat(saved).isNotSameAs(old);
        assertThat(old.getToken()).isEqualTo("old-token");
    }

    @Test
    void invite_shouldRefuseAfter10InvitationsIn24Hours() {
        when(referralRepository.countByInviter_UserIdAndCreatedAtAfter(1L, NOW.minusHours(24))).thenReturn(10L);

        assertThatThrownBy(() -> service.invite("anna@test.com", "fred@test.com", null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(ReferralServiceImpl.LIMIT_REACHED);
        verify(referralRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void invite_shouldAllowTheTenthInvitation() {
        when(referralRepository.countByInviter_UserIdAndCreatedAtAfter(1L, NOW.minusHours(24))).thenReturn(9L);

        assertThat(service.invite("anna@test.com", "fred@test.com", null)).isNotNull();
    }

    // --- reading ------------------------------------------------------------------

    @Test
    void getReferralsOf_shouldReturnTheInvitersInvitationsNewestFirst() {
        List<Referral> list = List.of(earlier("fred@test.com", NOW));
        when(referralRepository.findByInviter_UserIdOrderByCreatedAtDesc(1L)).thenReturn(list);

        assertThat(service.getReferralsOf("anna@test.com")).isSameAs(list);
    }

    @Test
    void invitesLeft_shouldCountTheLast24Hours_andNeverGoBelowZero() {
        when(referralRepository.countByInviter_UserIdAndCreatedAtAfter(1L, NOW.minusHours(24)))
                .thenReturn(3L, 12L);

        assertThat(service.invitesLeft("anna@test.com")).isEqualTo(7);
        assertThat(service.invitesLeft("anna@test.com")).isZero();
    }

    @Test
    void findOpenInvite_shouldReturnAnInvitationThatCanStillBeUsed() {
        Referral open = earlier("fred@test.com", NOW.minusDays(6));
        when(referralRepository.findByToken("tok")).thenReturn(Optional.of(open));

        assertThat(service.findOpenInvite(" tok ")).containsSame(open);
    }

    @Test
    void findOpenInvite_shouldIgnoreExpiredJoinedUnknownAndMissingTokens() {
        Referral expired = earlier("fred@test.com", NOW.minusDays(7));   // expires exactly now
        Referral joined = earlier("gina@test.com", NOW.minusDays(1));
        joined.setJoinedAt(NOW.minusHours(1));
        when(referralRepository.findByToken("expired")).thenReturn(Optional.of(expired));
        when(referralRepository.findByToken("joined")).thenReturn(Optional.of(joined));
        when(referralRepository.findByToken("unknown")).thenReturn(Optional.empty());

        assertThat(service.findOpenInvite("expired")).isEmpty();
        assertThat(service.findOpenInvite("joined")).isEmpty();
        assertThat(service.findOpenInvite("unknown")).isEmpty();
        assertThat(service.findOpenInvite(null)).isEmpty();
        assertThat(service.findOpenInvite("  ")).isEmpty();
    }

    @Test
    void markJoined_shouldLinkTheNewAccount_andPublishAnEvent() {
        Referral referral = earlier("fred@test.com", NOW.minusDays(1));
        User fred = new User();
        fred.setUserId(2L);

        service.markJoined(referral, fred);

        assertThat(referral.getJoinedUser()).isSameAs(fred);
        assertThat(referral.getJoinedAt()).isEqualTo(NOW);
        verify(referralRepository).save(referral);
        ArgumentCaptor<ReferralJoinedEvent> event = ArgumentCaptor.forClass(ReferralJoinedEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertThat(event.getValue().referralId()).isEqualTo(7L);
    }

    @Test
    void statusOf_shouldBeSentJoinedOrExpired() {
        Referral sent = earlier("a@test.com", NOW.minusDays(1));
        Referral expired = earlier("b@test.com", NOW.minusDays(8));
        Referral joined = earlier("c@test.com", NOW.minusDays(8));
        joined.setJoinedAt(NOW.minusDays(7).minusHours(1));

        assertThat(service.statusOf(sent)).isEqualTo(ReferralStatus.SENT);
        assertThat(service.statusOf(expired)).isEqualTo(ReferralStatus.EXPIRED);
        assertThat(service.statusOf(joined)).isEqualTo(ReferralStatus.JOINED);
    }
}
