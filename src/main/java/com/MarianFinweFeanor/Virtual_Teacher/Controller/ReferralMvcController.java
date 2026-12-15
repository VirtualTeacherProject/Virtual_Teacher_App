package com.MarianFinweFeanor.Virtual_Teacher.Controller;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Referral;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.ReferralService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * SCRUM-44: "Invite a friend". Any logged-in user sees their invitations; sending
 * needs a verified email (EmailVerificationFilter blocks the POST, the service checks again).
 */
@Controller
@RequestMapping("/referrals")
@PreAuthorize("isAuthenticated()")
public class ReferralMvcController {

    private final ReferralService referralService;

    public ReferralMvcController(ReferralService referralService) {
        this.referralService = referralService;
    }

    @GetMapping
    public String list(Principal principal, Model model) {
        List<Referral> referrals = referralService.getReferralsOf(principal.getName());
        Map<Long, String> statuses = new LinkedHashMap<>();
        referrals.forEach(r -> statuses.put(r.getReferralId(), referralService.statusOf(r).name()));
        model.addAttribute("referrals", referrals);
        model.addAttribute("statuses", statuses);
        model.addAttribute("invitesLeft", referralService.invitesLeft(principal.getName()));
        return "referrals";
    }

    @PostMapping
    public String invite(@RequestParam("friendEmail") String friendEmail,
                         @RequestParam(name = "message", required = false) String message,
                         Principal principal,
                         RedirectAttributes ra) {
        try {
            Referral referral = referralService.invite(principal.getName(), friendEmail, message);
            ra.addFlashAttribute("msg", "Invitation sent to " + referral.getInvitedEmail() + ".");
        } catch (IllegalArgumentException | IllegalStateException e) {
            ra.addFlashAttribute("error", e.getMessage());
            ra.addFlashAttribute("friendEmail", friendEmail);
            ra.addFlashAttribute("message", message);
        }
        return "redirect:/referrals";
    }
}
