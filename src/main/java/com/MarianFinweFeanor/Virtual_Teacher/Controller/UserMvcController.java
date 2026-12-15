package com.MarianFinweFeanor.Virtual_Teacher.Controller;

import ch.qos.logback.classic.encoder.JsonEncoder;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Referral;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Model.UserRole;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.ReferralService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.UserService;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityDuplicateException;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.WebDataBinder;

import java.util.Optional;

@Controller
public class UserMvcController {

    private static final Logger log = LoggerFactory.getLogger(UserMvcController.class);

    private final UserService userService;
    private final ReferralService referralService;   // SCRUM-44

    public UserMvcController(UserService userService, ReferralService referralService) {
        this.userService = userService;
        this.referralService = referralService;
    }

    /** SCRUM-53: only the fields on the register form can be bound (no userId, status,
     * teacherApproved or emailVerified); role is checked by UserService.registerUser. */
    @InitBinder("user")
    public void allowRegisterFields(WebDataBinder binder) {
        binder.setAllowedFields("email", "password", "firstName", "lastName", "profilePicture", "role");
    }

    @ModelAttribute("user") //factory method
    public User prepareUser() {
        User u = new User();
        u.setStatus("ACTIVE");
        u.setRole(UserRole.STUDENT);
        return u;
    }

    /** ?ref=<token>: the link from a friend's invitation (SCRUM-44) fills in the invited address. */
    @GetMapping("/register")
    public String showRegisterForm(@RequestParam(name = "ref", required = false) String ref,
                                   @ModelAttribute("user") User user,
                                   Model model) {
        addInvitation(ref, model).ifPresent(r -> user.setEmail(r.getInvitedEmail()));
        return "register";
    }

    @PostMapping("/register")
    public String registerUser(@Valid @ModelAttribute("user") User user,
                               BindingResult br,
                               @RequestParam(name = "ref", required = false) String ref,
                               Model model,
                               RedirectAttributes ra) {
        if (br.hasErrors()) {
            addInvitation(ref, model);
            return "register";
        }

        try {
            // SCRUM-53: create-only, STUDENT or TEACHER; SCRUM-44: credits the invitation
            User saved = userService.registerUser(user, ref);
            if (saved.isEmailVerified()) {
                ra.addFlashAttribute("msg", "Account created! Your email address was confirmed "
                        + "through your invitation. You can log in now.");
            } else {
                // SCRUM-43: registerUser sent the verification link
                ra.addFlashAttribute("msg", "Account created! We sent a verification link to "
                        + user.getEmail() + ". You can log in now, but you need to verify your email "
                        + "before you can enrol, submit work or post.");
            }
            return "redirect:/login";
        }
        catch (EntityDuplicateException e) {
            br.rejectValue("email", "duplicate", "Email is already registered.");
        }

        catch (IllegalArgumentException e) {   // SCRUM-53: e.g. role=ADMIN
            br.reject("registerError", e.getMessage());
        }

        catch (org.springframework.dao.DataIntegrityViolationException e) {
            //e.printStackTrace();
            log.warn("Failed to register user due to data integrity issue: {}", e.getMessage());
            br.reject("saveError", "Could not register user due to invalid data.");
        }
        addInvitation(ref, model);
        return "register";
    }

    /** SCRUM-44: who invited the visitor, or a note that the link no longer works. */
    private Optional<Referral> addInvitation(String ref, Model model) {
        if (ref == null || ref.isBlank()) {
            return Optional.empty();
        }
        Optional<Referral> invitation = referralService.findOpenInvite(ref);
        if (invitation.isPresent()) {
            User inviter = invitation.get().getInviter();
            String name = ((inviter.getFirstName() == null ? "" : inviter.getFirstName()) + " "
                    + (inviter.getLastName() == null ? "" : inviter.getLastName())).trim();
            model.addAttribute("ref", ref.trim());
            model.addAttribute("invitedBy", name.isEmpty() ? inviter.getEmail() : name);
            model.addAttribute("invitedEmail", invitation.get().getInvitedEmail());
        } else {
            model.addAttribute("inviteError", "This invitation link has expired or was already used. "
                    + "You can still create an account.");
        }
        return invitation;
    }

    public static void main(String[] args) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        System.out.println("AUTH=" + auth.getName() + " " + auth.getAuthorities());

    }

}




