package com.MarianFinweFeanor.Virtual_Teacher;

import com.MarianFinweFeanor.Virtual_Teacher.Controller.ReferralMvcController;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Referral;
import com.MarianFinweFeanor.Virtual_Teacher.Model.ReferralStatus;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Model.UserRole;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.ReferralService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** SCRUM-44: the "Invite a friend" page. */
@ActiveProfiles("test")
@WebMvcTest(ReferralMvcController.class)
@AutoConfigureMockMvc(addFilters = false)
@WithMockUser(username = ReferralMvcControllerTest.ANNA, roles = "STUDENT")
class ReferralMvcControllerTest {

    static final String ANNA = "anna@test.com";
    private static final java.security.Principal PRINCIPAL =
            new org.springframework.security.authentication.TestingAuthenticationToken(ANNA, "n/a", "ROLE_STUDENT");

    @Autowired private MockMvc mockMvc;

    @MockBean private ReferralService referralService;
    @MockBean private UserRepository userRepository;   // GlobalModelAttributes

    private User anna;

    @BeforeEach
    void setUp() {
        anna = new User();
        anna.setEmail(ANNA);
        anna.setFirstName("Anna");
        anna.setLastName("Smith");
        anna.setRole(UserRole.STUDENT);
        anna.setEmailVerified(true);
        given(userRepository.findByEmail(ANNA)).willReturn(Optional.of(anna));
        given(referralService.invitesLeft(ANNA)).willReturn(8);
    }

    private Referral referral(long id, String email) {
        Referral r = new Referral();
        r.setReferralId(id);
        r.setInviter(anna);
        r.setInvitedEmail(email);
        r.setToken("t" + id);
        r.setCreatedAt(LocalDateTime.of(2026, 12, 14, 10, 0));
        r.setExpiresAt(LocalDateTime.of(2026, 12, 21, 10, 0));
        return r;
    }

    @Test
    void list_shouldShowTheInvitationsWithTheirStatus_andHowManyAreLeft() throws Exception {
        Referral sent = referral(1, "fred@test.com");
        Referral joined = referral(2, "gina@test.com");
        given(referralService.getReferralsOf(ANNA)).willReturn(List.of(sent, joined));
        given(referralService.statusOf(sent)).willReturn(ReferralStatus.SENT);
        given(referralService.statusOf(joined)).willReturn(ReferralStatus.JOINED);

        mockMvc.perform(get("/referrals").principal(PRINCIPAL))
                .andExpect(status().isOk())
                .andExpect(view().name("referrals"))
                .andExpect(content().string(containsString("fred@test.com")))
                .andExpect(content().string(containsString("gina@test.com")))
                .andExpect(content().string(containsString("Joined")))
                .andExpect(content().string(containsString("id=\"invites-left\"")))
                .andExpect(model().attribute("invitesLeft", 8));
    }

    @Test
    void list_withoutInvitations_shouldSaySo() throws Exception {
        given(referralService.getReferralsOf(ANNA)).willReturn(List.of());

        mockMvc.perform(get("/referrals").principal(PRINCIPAL))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("You have not invited anyone yet.")));
    }

    @Test
    void list_forAnUnverifiedUser_shouldAskThemToVerifyFirst() throws Exception {
        anna.setEmailVerified(false);
        given(referralService.getReferralsOf(ANNA)).willReturn(List.of());

        mockMvc.perform(get("/referrals").principal(PRINCIPAL))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"referral-verify\"")));
    }

    @Test
    void invite_shouldSendAndRedirectWithAMessage() throws Exception {
        given(referralService.invite(ANNA, "Fred@Test.com", "Join me")).willReturn(referral(3, "fred@test.com"));

        mockMvc.perform(post("/referrals").principal(PRINCIPAL).param("friendEmail", "Fred@Test.com").param("message", "Join me"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/referrals"))
                .andExpect(flash().attribute("msg", "Invitation sent to fred@test.com."));

        verify(referralService).invite(ANNA, "Fred@Test.com", "Join me");
    }

    @Test
    void invite_shouldShowTheReason_andKeepWhatWasTyped_whenRefused() throws Exception {
        given(referralService.invite(any(), any(), any()))
                .willThrow(new IllegalStateException("You already invited fred@test.com in the last 24 hours."));

        mockMvc.perform(post("/referrals").principal(PRINCIPAL).param("friendEmail", "fred@test.com").param("message", "Hi"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("error", "You already invited fred@test.com in the last 24 hours."))
                .andExpect(flash().attribute("friendEmail", "fred@test.com"))
                .andExpect(flash().attribute("message", "Hi"));
    }

    @Test
    void invite_shouldShowTheReason_forAnInvalidAddress() throws Exception {
        given(referralService.invite(any(), any(), any()))
                .willThrow(new IllegalArgumentException("Please enter a valid email address."));

        mockMvc.perform(post("/referrals").principal(PRINCIPAL).param("friendEmail", "nope"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("error", "Please enter a valid email address."));
    }
}
