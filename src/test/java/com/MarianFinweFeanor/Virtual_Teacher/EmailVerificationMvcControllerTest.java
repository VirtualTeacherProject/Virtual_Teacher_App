package com.MarianFinweFeanor.Virtual_Teacher;

import com.MarianFinweFeanor.Virtual_Teacher.Controller.EmailVerificationMvcController;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.EmailVerificationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** SCRUM-43: the link from the email and the "verify your email" page. */
@ActiveProfiles("test")
@WebMvcTest(EmailVerificationMvcController.class)
@AutoConfigureMockMvc(addFilters = false)
class EmailVerificationMvcControllerTest {

    private static final String EMAIL = "anna@test.com";

    @Autowired private MockMvc mockMvc;

    @MockBean private EmailVerificationService emailVerificationService;
    @MockBean private UserRepository userRepository;   // GlobalModelAttributes

    private static TestingAuthenticationToken asAnna() {
        return new TestingAuthenticationToken(EMAIL, null, "ROLE_STUDENT");
    }

    @Test
    void link_shouldVerifyTheAddress_evenWithoutLoggingIn() throws Exception {
        User anna = new User();
        anna.setEmail(EMAIL);
        given(emailVerificationService.verify("abc")).willReturn(anna);

        mockMvc.perform(get("/verify-email").param("token", "abc"))
                .andExpect(status().isOk())
                .andExpect(view().name("verify-email"))
                .andExpect(content().string(containsString("id=\"link-ok\"")))
                .andExpect(content().string(containsString(EMAIL)))
                .andExpect(content().string(containsString("Log in")));
    }

    @Test
    void link_shouldExplainWhatIsWrong_withABadToken() throws Exception {
        given(emailVerificationService.verify("old"))
                .willThrow(new IllegalArgumentException("This verification link has expired."));

        mockMvc.perform(get("/verify-email").param("token", "old"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"link-error\"")))
                .andExpect(content().string(containsString("This verification link has expired.")))
                .andExpect(content().string(not(containsString("id=\"link-ok\""))));
    }

    @Test
    void page_shouldOfferANewLink_toAnUnverifiedUser() throws Exception {
        given(emailVerificationService.isVerified(EMAIL)).willReturn(false);

        mockMvc.perform(get("/verify-email").param("required", "").principal(asAnna()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"verify-required\"")))
                .andExpect(content().string(containsString("id=\"resend-form\"")))
                .andExpect(content().string(containsString(EMAIL)));
    }

    @Test
    void page_shouldSayVerified_toAVerifiedUser() throws Exception {
        given(emailVerificationService.isVerified(EMAIL)).willReturn(true);

        mockMvc.perform(get("/verify-email").principal(asAnna()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"already-verified\"")))
                .andExpect(content().string(not(containsString("id=\"resend-form\""))))
                .andExpect(content().string(not(containsString("id=\"verify-required\""))));
    }

    @Test
    void resend_shouldSendANewLink() throws Exception {
        given(emailVerificationService.resend(EMAIL)).willReturn(true);

        mockMvc.perform(post("/verify-email/resend").principal(asAnna()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/verify-email"))
                .andExpect(flash().attribute("msg", "We sent a new verification link to " + EMAIL + "."));
        verify(emailVerificationService).resend(EMAIL);
    }

    @Test
    void resend_shouldSayWhenTheMailCouldNotBeSent() throws Exception {
        given(emailVerificationService.resend(EMAIL)).willReturn(false);

        mockMvc.perform(post("/verify-email/resend").principal(asAnna()))
                .andExpect(flash().attribute("error", "The email could not be sent. Please try again later."));
    }

    @Test
    void resend_shouldShowTheReason_whenRefused() throws Exception {
        given(emailVerificationService.resend(EMAIL)).willThrow(new IllegalStateException("Wait a minute."));

        mockMvc.perform(post("/verify-email/resend").principal(asAnna()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("error", "Wait a minute."));
    }
}
