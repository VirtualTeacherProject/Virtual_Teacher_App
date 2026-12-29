package com.MarianFinweFeanor.Virtual_Teacher.Controller;

import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.TutoringService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.UserService;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.function.Function;

/**
 * SCRUM-32: an approved teacher manages their own tutoring times. Not for admins: only
 * teachers have a profile page that shows them.
 */
@Controller
@RequestMapping("/profile/tutoring")
@PreAuthorize("hasRole('TEACHER')")
public class TutoringMvcController {

    private final TutoringService tutoringService;
    private final UserService userService;

    public TutoringMvcController(TutoringService tutoringService, UserService userService) {
        this.tutoringService = tutoringService;
        this.userService = userService;
    }

    /** GET /profile/tutoring */
    @GetMapping
    public String showTutoring(Principal principal, Model model) {
        String email = principal.getName();
        userService.ensureApprovedTeacher(email);
        model.addAttribute("teacher", userService.findByEmail(email));
        model.addAttribute("slots", tutoringService.getOwnSlots(email));
        model.addAttribute("days", DayOfWeek.values());
        return "tutoring";
    }

    /** POST /profile/tutoring — switches tutoring on or off */
    @PostMapping
    public String setEnabled(@RequestParam(defaultValue = "false") boolean enabled,
                             Principal principal,
                             RedirectAttributes ra) {
        userService.ensureApprovedTeacher(principal.getName());
        tutoringService.setTutoringEnabled(principal.getName(), enabled);
        ra.addFlashAttribute("msg", enabled
                ? "Tutoring is on. Your times are shown on your profile page."
                : "Tutoring is off. Your times are kept but nobody else sees them.");
        return "redirect:/profile/tutoring";
    }

    /** POST /profile/tutoring/slots */
    @PostMapping("/slots")
    public String addSlot(@RequestParam(required = false) String day,
                          @RequestParam(required = false) String start,
                          @RequestParam(required = false) String end,
                          Principal principal,
                          RedirectAttributes ra) {
        userService.ensureApprovedTeacher(principal.getName());
        try {
            tutoringService.addSlot(principal.getName(),
                    parse(day, DayOfWeek::valueOf), parseTime(start), parseTime(end));
            ra.addFlashAttribute("msg", "Time added.");
        } catch (IllegalArgumentException ex) {
            ra.addFlashAttribute("error", ex.getMessage());
        } catch (DataIntegrityViolationException ex) {   // the form was sent twice at once
            ra.addFlashAttribute("error", "You already have a time that starts then.");
        }
        return "redirect:/profile/tutoring";
    }

    /** POST /profile/tutoring/slots/{slotId}/delete */
    @PostMapping("/slots/{slotId}/delete")
    public String deleteSlot(@PathVariable Long slotId, Principal principal, RedirectAttributes ra) {
        userService.ensureApprovedTeacher(principal.getName());
        try {
            tutoringService.deleteSlot(principal.getName(), slotId);
            ra.addFlashAttribute("msg", "Time removed.");
        } catch (EntityNotFoundException ex) {
            ra.addFlashAttribute("error", "That time was not found. It may already be removed.");
        }
        return "redirect:/profile/tutoring";
    }

    private static LocalTime parseTime(String value) {
        return parse(value, text -> LocalTime.parse(text).truncatedTo(ChronoUnit.MINUTES));
    }

    /** null for a missing or unreadable value; the service refuses it with a message for the form. */
    private static <T> T parse(String value, Function<String, T> parser) {
        try {
            return value == null ? null : parser.apply(value);
        } catch (IllegalArgumentException | DateTimeException ex) {
            return null;
        }
    }
}
