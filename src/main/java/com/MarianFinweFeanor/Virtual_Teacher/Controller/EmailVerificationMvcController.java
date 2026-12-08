package com.MarianFinweFeanor.Virtual_Teacher.Controller;

import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.EmailVerificationService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;

/** SCRUM-43: the verification link from the email, and asking for a new one. */
@Controller
public class EmailVerificationMvcController {

    private final EmailVerificationService emailVerificationService;

    public EmailVerificationMvcController(EmailVerificationService emailVerificationService) {
        this.emailVerificationService = emailVerificationService;
    }

    /**
     * With a token: the link from the email (works without logging in).
     * Without: the "verify your email" page, where unverified users are sent
     * when they try to change something (?required).
     */
    @GetMapping("/verify-email")
    public String verifyEmail(@RequestParam(required = false) String token,
                              @RequestParam(required = false) String required,
                              Principal principal,
                              Model model) {
        if (token != null) {
            try {
                User user = emailVerificationService.verify(token);
                model.addAttribute("verified", true);
                model.addAttribute("verifiedEmail", user.getEmail());
            } catch (IllegalArgumentException e) {
                model.addAttribute("linkError", e.getMessage());
            }
            model.addAttribute("loggedIn", principal != null);
            return "verify-email";
        }

        model.addAttribute("loggedIn", principal != null);
        model.addAttribute("required", required != null);
        if (principal != null) {
            model.addAttribute("verified", emailVerificationService.isVerified(principal.getName()));
            model.addAttribute("email", principal.getName());
        }
        return "verify-email";
    }

    /** POST /verify-email/resend: a new link for the logged-in user. */
    @PostMapping("/verify-email/resend")
    public String resend(Principal principal, RedirectAttributes ra) {
        try {
            boolean sent = emailVerificationService.resend(principal.getName());
            if (sent) {
                ra.addFlashAttribute("msg", "We sent a new verification link to " + principal.getName() + ".");
            } else {
                ra.addFlashAttribute("error", "The email could not be sent. Please try again later.");
            }
        } catch (IllegalStateException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/verify-email";
    }
}
