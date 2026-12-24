package com.MarianFinweFeanor.Virtual_Teacher.Controller;

import com.MarianFinweFeanor.Virtual_Teacher.Model.CourseGroup;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Enrollment;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseGroupService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.UserService;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityDuplicateException;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/** SCRUM-30: the course's own teacher or an admin manages its student groups. */
@Controller
@RequestMapping("/courses/{courseId}/groups")
@PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
public class CourseGroupMvcController {

    static final String MEMBER_PREFIX = "enrollment_";

    private final CourseGroupService courseGroupService;
    private final UserService userService;

    public CourseGroupMvcController(CourseGroupService courseGroupService, UserService userService) {
        this.courseGroupService = courseGroupService;
        this.userService = userService;
    }

    /** GET /courses/{courseId}/groups */
    @GetMapping
    public String showGroups(@PathVariable Long courseId, Principal principal, Model model) {
        String email = principal.getName();
        userService.ensureApprovedTeacher(email);
        List<Enrollment> enrollments = courseGroupService.getEnrollments(courseId, email);
        model.addAttribute("course", courseGroupService.getManagedCourse(courseId, email));
        model.addAttribute("groups", courseGroupService.getGroups(courseId, email));
        model.addAttribute("enrollments", enrollments);
        model.addAttribute("memberCounts", enrollments.stream()
                .filter(e -> e.getCourseGroup() != null)
                .collect(Collectors.groupingBy(e -> e.getCourseGroup().getGroupId(), Collectors.counting())));
        model.addAttribute("maxNameLength", CourseGroup.MAX_NAME_LENGTH);
        return "course-groups";
    }

    /** POST /courses/{courseId}/groups */
    @PostMapping
    public String createGroup(@PathVariable Long courseId,
                              @RequestParam(required = false) String name,
                              Principal principal,
                              RedirectAttributes ra) {
        return change(courseId, principal, ra, () -> "Group "
                + courseGroupService.createGroup(courseId, principal.getName(), name).getName() + " created.");
    }

    /** POST /courses/{courseId}/groups/{groupId}/rename */
    @PostMapping("/{groupId}/rename")
    public String renameGroup(@PathVariable Long courseId,
                              @PathVariable Long groupId,
                              @RequestParam(required = false) String name,
                              Principal principal,
                              RedirectAttributes ra) {
        return change(courseId, principal, ra, () -> "Group renamed to "
                + courseGroupService.renameGroup(courseId, groupId, principal.getName(), name).getName() + ".");
    }

    /** POST /courses/{courseId}/groups/{groupId}/delete */
    @PostMapping("/{groupId}/delete")
    public String deleteGroup(@PathVariable Long courseId,
                              @PathVariable Long groupId,
                              Principal principal,
                              RedirectAttributes ra) {
        return change(courseId, principal, ra, () -> {
            courseGroupService.deleteGroup(courseId, groupId, principal.getName());
            return "Group deleted. Its students are still enrolled.";
        });
    }

    /** POST /courses/{courseId}/groups/members — parameters enrollment_{enrollmentId}={groupId, or empty} */
    @PostMapping("/members")
    public String assignGroups(@PathVariable Long courseId,
                               @RequestParam Map<String, String> params,
                               Principal principal,
                               RedirectAttributes ra) {
        return change(courseId, principal, ra, () -> {
            int changed = courseGroupService.assignGroups(courseId, principal.getName(), readAssignments(params));
            return changed == 0 ? "Nothing changed."
                    : changed + (changed == 1 ? " student" : " students") + " changed group.";
        });
    }

    private static Map<Long, Long> readAssignments(Map<String, String> params) {
        Map<Long, Long> assignments = new HashMap<>();
        params.forEach((name, value) -> {
            if (name.startsWith(MEMBER_PREFIX)) {
                assignments.put(Long.valueOf(name.substring(MEMBER_PREFIX.length())),
                        value.isBlank() ? null : Long.valueOf(value));
            }
        });
        return assignments;
    }

    /** Runs a change and goes back to the page with its message, or with the reason it was refused. */
    private String change(Long courseId, Principal principal, RedirectAttributes ra, Supplier<String> action) {
        userService.ensureApprovedTeacher(principal.getName());
        try {
            ra.addFlashAttribute("msg", action.get());
        } catch (NumberFormatException ex) {
            ra.addFlashAttribute("error", "The groups could not be read. Please try again.");
        } catch (IllegalArgumentException | EntityDuplicateException ex) {
            ra.addFlashAttribute("error", ex.getMessage());
        } catch (EntityNotFoundException | DataIntegrityViolationException ex) {
            // Two people changed the groups at once: a group is gone or its name was just taken.
            // A missing course ends as a 404 on the page this redirects to.
            ra.addFlashAttribute("error", "The groups were changed in the meantime. Check the list and try again.");
        }
        return "redirect:/courses/" + courseId + "/groups";
    }
}
