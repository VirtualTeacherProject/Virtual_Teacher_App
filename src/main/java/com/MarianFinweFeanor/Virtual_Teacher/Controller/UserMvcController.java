package com.MarianFinweFeanor.Virtual_Teacher.Controller;

import ch.qos.logback.classic.encoder.JsonEncoder;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Model.UserRole;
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
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.WebDataBinder;

@Controller
public class UserMvcController {

    private static final Logger log = LoggerFactory.getLogger(UserMvcController.class);

    private final UserService userService;

    public UserMvcController(UserService userService) {
        this.userService = userService;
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

    @GetMapping("/register")
    public String showRegisterForm() {

        return "register"; // model already has "user" via @ModelAttribute
    }

    @PostMapping("/register")
    public String registerUser(@Valid @ModelAttribute("user") User user,
                               BindingResult br,
                               RedirectAttributes ra) {
        if (br.hasErrors()) {
            return "register";
        }

        try {
            userService.registerUser(user); // SCRUM-53: create-only, STUDENT or TEACHER
            // SCRUM-43: registerUser sent the verification link
            ra.addFlashAttribute("msg", "Account created! We sent a verification link to "
                    + user.getEmail() + ". You can log in now, but you need to verify your email "
                    + "before you can enrol, submit work or post.");
            return "redirect:/login";
        }
        catch (EntityDuplicateException e) {
            br.rejectValue("email", "duplicate", "Email is already registered.");
            return "register";
        }

        catch (IllegalArgumentException e) {   // SCRUM-53: e.g. role=ADMIN
            br.reject("registerError", e.getMessage());
            return "register";
        }

        catch (org.springframework.dao.DataIntegrityViolationException e) {
            //e.printStackTrace();
            log.warn("Failed to register user due to data integrity issue: {}", e.getMessage());
            br.reject("saveError", "Could not register user due to invalid data.");
            return "register";
        }

    }

    public static void main(String[] args) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        System.out.println("AUTH=" + auth.getName() + " " + auth.getAuthorities());

    }

}




