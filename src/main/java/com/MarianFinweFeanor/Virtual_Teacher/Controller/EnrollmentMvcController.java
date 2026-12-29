package com.MarianFinweFeanor.Virtual_Teacher.Controller;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Course;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Enrollment;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Model.UserRole;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.EnrollmentRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.CourseServiceImpl;
import com.MarianFinweFeanor.Virtual_Teacher.Model.StudentAttendanceEntry;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.AttendanceService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CertificateService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseAccessService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseGroupService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CoursePrerequisiteService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseResourceService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.ResourceRequestService;
import com.MarianFinweFeanor.Virtual_Teacher.Model.ResourceRequest;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.EnrollmentService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.ExamService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.UserService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.UserServiceImpl;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityDuplicateException;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/courses")
public class EnrollmentMvcController {

    private final UserService userService;
    private final CourseService courseService;
    private final EnrollmentService enrollmentService;
    private EnrollmentRepository enrollmentRepository;
    private final CourseAccessService courseAccessService;      // SCRUM-34 resource gate
    private final CourseResourceService courseResourceService;  // SCRUM-34
    private final ResourceRequestService resourceRequestService; // SCRUM-35
    private final AttendanceService attendanceService;           // SCRUM-29
    private final CoursePrerequisiteService prerequisiteService; // SCRUM-48
    private final CertificateService certificateService;         // SCRUM-47
    private final ExamService examService;                       // SCRUM-16
    private final CourseGroupService courseGroupService;         // SCRUM-30

    public EnrollmentMvcController(UserService userService,
                                   CourseService courseService,
                                   EnrollmentRepository enrollmentRepository,
                                   EnrollmentService enrollmentService,
                                   CourseAccessService courseAccessService,
                                   CourseResourceService courseResourceService,
                                   ResourceRequestService resourceRequestService,
                                   AttendanceService attendanceService,
                                   CoursePrerequisiteService prerequisiteService,
                                   CertificateService certificateService,
                                   ExamService examService,
                                   CourseGroupService courseGroupService) {
        this.userService = userService;
        this.courseService = courseService;
        this.enrollmentService = enrollmentService;
        this.enrollmentRepository = enrollmentRepository;
        this.courseAccessService = courseAccessService;
        this.courseResourceService = courseResourceService;
        this.resourceRequestService = resourceRequestService;
        this.attendanceService = attendanceService;
        this.prerequisiteService = prerequisiteService;
        this.certificateService = certificateService;
        this.examService = examService;
        this.courseGroupService = courseGroupService;
    }

    // --- List Courses (public) ----------------------------------------------

    /** GET /courses — everyone can browse */
    @GetMapping("")
    public String listCourses(Model model, Principal principal) {
        //var all = courseService.getAllCourses();

        boolean canManageCourses = canManageCourses(principal);

        var all = courseService.getVisibleCourses(
                principal == null ? null : principal.getName(),
                canManageCourses
        );

        var enrolledIds = (principal == null)
                ? java.util.Collections.<Long>emptySet()
                : enrollmentService.getEnrolledCourseIds(principal.getName());

        boolean isTeacher = hasRole("ROLE_TEACHER");
        if (principal != null) {
            var auth = SecurityContextHolder.getContext().getAuthentication();
            isTeacher = auth != null && auth.getAuthorities().stream()
                    .anyMatch(a -> "ROLE_TEACHER".equals(a.getAuthority()));
        }

        model.addAttribute("courses", all);
        model.addAttribute("managedIds", managedCourseIds(all, principal));   // SCRUM-52
        model.addAttribute("enrolledIds", enrolledIds);
        model.addAttribute("isTeacher", isTeacher);
        return "courses";
    }

    @GetMapping("/search")
    public String searchCourses(@RequestParam(required = false) String query, Model model,
                                Principal principal) {
        boolean canManageCourses = canManageCourses(principal);

        List<Course> courses = courseService.searchVisibleCoursesByTitle(
                query,
                principal == null ? null : principal.getName(),
                canManageCourses
        );

        var enrolledIds = (principal == null)
                ? java.util.Collections.<Long>emptySet()
                : enrollmentService.getEnrolledCourseIds(principal.getName());

        boolean isTeacher = hasRole("ROLE_TEACHER");
        if (principal != null) {
            var auth = SecurityContextHolder.getContext().getAuthentication();
            isTeacher = auth != null && auth.getAuthorities().stream()
                    .anyMatch(a -> "ROLE_TEACHER".equals(a.getAuthority()));
        }

        model.addAttribute("courses", courses);
        model.addAttribute("managedIds", managedCourseIds(courses, principal));   // SCRUM-52
        model.addAttribute("enrolledIds", enrolledIds);
        model.addAttribute("isTeacher", isTeacher);
        model.addAttribute("query", query);
        return "courses";
    }

    /** SCRUM-53: the add and edit course forms may set only these fields (not courseId, teacher or status). */
    @InitBinder("course")
    public void allowCourseFields(WebDataBinder binder) {
        binder.setAllowedFields("title", "description", "topic", "startDate",
                "passingGrade", "attendanceRequired", "lecturesInOrder");
    }

    /** GET /courses/add (TEACHER) */
    @GetMapping("/add")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public String showAddCourseForm(Model model, Principal principal) {
        userService.ensureApprovedTeacher(principal.getName());
        model.addAttribute("course", new Course());
        model.addAttribute("topicSuggestions", courseService.getTopicSuggestions());   // SCRUM-48 follow-up
        return "add-course";
    }

    /** POST /courses/add (TEACHER) */
    @PostMapping("/add")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public String submitAddCourse(@Valid @ModelAttribute("course") Course course,
                                  BindingResult br,
                                  Principal principal,
                                  Model model,
                                  RedirectAttributes ra) {
        userService.ensureApprovedTeacher(principal.getName());

        if (br.hasErrors()) {
            model.addAttribute("topicSuggestions", courseService.getTopicSuggestions());
            return "add-course";
        }

        // attach owner
        var me = userService.findByEmail(principal.getName());
        course.setTeacher(me);

        // DEFAULT if left empty in the form
        if (course.getStartDate() == null) {
            course.setStartDate(LocalDateTime.now());  // or any business default
        }

        course.setStatus("DRAFT");

        courseService.createCourse(course);
        ra.addFlashAttribute("msg", "Course created as draft!");
        return "redirect:/courses";
    }

    /** GET /courses/{id}/edit (TEACHER) */
    @GetMapping("/{id}/edit")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public String showEditCourseForm(@PathVariable Long id, Model model, Principal principal) {

        userService.ensureApprovedTeacher(principal.getName());
        var c = courseService.getCourseById(id)
                .orElseThrow(() -> new EntityNotFoundException("Course", id));
        courseAccessService.ensureCanManageCourse(c, principal.getName());   // SCRUM-52

        model.addAttribute("course", c);
        model.addAttribute("topicSuggestions", courseService.getTopicSuggestions());   // SCRUM-48 follow-up
        return "edit-course";
    }

    /** POST /courses/{id}/edit (TEACHER) */
    @PostMapping("/{id}/edit")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public String submitEditCourse(@PathVariable Long id,
                                   @ModelAttribute("course") Course updated,
                                   BindingResult br,
                                   RedirectAttributes ra,
                                   Model model,
                                   Principal principal) {
        userService.ensureApprovedTeacher(principal.getName());

        Course existing = courseService.getCourseById(id)
                .orElseThrow(() -> new EntityNotFoundException("Course", id));
        courseAccessService.ensureCanManageCourse(existing, principal.getName());   // SCRUM-52

        if (br.hasErrors()) {
            model.addAttribute("topicSuggestions", courseService.getTopicSuggestions());
            return "edit-course";
        }

        existing.setTitle(updated.getTitle());
        existing.setTopic(updated.getTopic());
        existing.setDescription(updated.getDescription());
        existing.setAttendanceRequired(updated.isAttendanceRequired()); // SCRUM-45
        existing.setLecturesInOrder(updated.isLecturesInOrder());       // SCRUM-51 part B

        if (updated.getPassingGrade() != null) {
            existing.setPassingGrade(updated.getPassingGrade());
        }

        if (existing.getStatus() == null || existing.getStatus().isBlank()) {
            existing.setStatus("DRAFT");
        }

        // Only overwrite startDate if user actually provided one
        if (updated.getStartDate() != null) {
            existing.setStartDate(updated.getStartDate());
        }

        courseService.updateCourse(id, existing);
        ra.addFlashAttribute("msg", "Course updated!");
        return "redirect:/courses/" + id;
    }

    // --- Course Detail (public) ---------------------------------------------

    /** GET /courses/{id} — public detail; enroll actions are gated in the view */
    @GetMapping("/{id:\\d+}")
    public String courseDetail(@PathVariable Long id,
                               Model model,
                               Principal principal) {
        var course = courseService.getCourseById(id)
                .orElseThrow(() -> new EntityNotFoundException("Course", id));

        if (!canViewCourse(course, principal)) {
            throw new EntityNotFoundException("Course", id);
        }


        boolean enrolled = principal != null &&
                userService.getEnrolledCourses(principal.getName())
                        .stream()
                        .map(Course::getCourseId)
                        .anyMatch(cid -> cid.equals(id));

        Enrollment enrollment = null;
        if (principal != null) {
            enrollment = enrollmentRepository
                    .findByStudent_EmailAndCourse_CourseId(principal.getName(),
                            course.getCourseId())
                    .orElse(null);

            model.addAttribute("currentUser", userService
                    .findByEmail(principal.getName()));
        }

        // SCRUM-31: reviews are shown to everyone who can see the course
        model.addAttribute("reviews", enrollmentService.getCourseReviews(id));
        model.addAttribute("averageRating", enrollmentService.getAverageRating(id));
        model.addAttribute("minReviewLength", EnrollmentService.MIN_REVIEW_LENGTH);
        model.addAttribute("maxReviewLength", EnrollmentService.MAX_REVIEW_LENGTH);

        // SCRUM-34: additional resources only after enrollment (or for course managers)
        String email = principal == null ? null : principal.getName();
        boolean canAccessContent = courseAccessService.canAccessCourseContent(course, email);
        model.addAttribute("canAccessContent", canAccessContent);
        model.addAttribute("resources",
                canAccessContent ? courseResourceService.getResources(id, email) : List.of());
        model.addAttribute("hasResources", courseResourceService.hasResources(id));

        // SCRUM-35: managers see every request; an enrolled student sees only their own
        // SCRUM-52: "manager" means the course's own teacher or an admin
        boolean canManage = courseAccessService.canManageCourse(course, email);
        model.addAttribute("canManageCourse", canManage);
        // SCRUM-37: assistants edit lectures and resources, nothing else
        model.addAttribute("canEditContent", canManage || courseAccessService.canEditCourseContent(course, email));
        boolean canRequestResources = canAccessContent && !canManage && enrollment != null;
        model.addAttribute("canRequestResources", canRequestResources);
        model.addAttribute("resourceRequests",
                canManage ? resourceRequestService.getRequestsForCourse(id, email) : List.of());
        model.addAttribute("ownResourceRequests",
                canRequestResources ? resourceRequestService.getOwnRequests(id, email) : List.of());
        // SCRUM-36: an enrolled student also sees the requests a teacher assigned to them;
        // managers get the statuses and the students they can assign
        model.addAttribute("assignedResourceRequests",
                canAccessContent && !canManage ? resourceRequestService.getAssignedRequests(id, email) : List.of());
        model.addAttribute("requestStatuses", ResourceRequest.STATUSES);
        model.addAttribute("assignableStudents", canManage
                ? enrollmentService.getStudentsInCourse(id).stream()
                        .filter(u -> u.getRole() == UserRole.STUDENT)
                        .toList()
                : List.of());
        model.addAttribute("maxResponseLength", ResourceRequest.MAX_RESPONSE_LENGTH);
        model.addAttribute("minRequestLength", ResourceRequest.MIN_MESSAGE_LENGTH);
        model.addAttribute("maxRequestLength", ResourceRequest.MAX_MESSAGE_LENGTH);

        model.addAttribute("enrollment", enrollment);
        model.addAttribute("certificateAvailable", certificateService.isEligible(enrollment));   // SCRUM-47

        // SCRUM-29: an enrolled user sees only their own attendance
        List<StudentAttendanceEntry> ownAttendance = attendanceService.getOwnAttendance(enrollment);
        model.addAttribute("ownAttendance", ownAttendance);
        model.addAttribute("ownPresentCount",
                ownAttendance.stream().filter(StudentAttendanceEntry::isPresent).count());
        model.addAttribute("ownAbsentCount",
                ownAttendance.stream().filter(StudentAttendanceEntry::isAbsent).count());

        // SCRUM-30: an enrolled student sees their own group and who is in it
        model.addAttribute("ownGroupMembers", courseGroupService.getGroupMembers(enrollment));

        // SCRUM-48: prerequisites; the required ones still to complete block enrolling
        var prerequisites = prerequisiteService.getPrerequisites(id);
        model.addAttribute("prerequisites", prerequisites);
        model.addAttribute("missingRequiredIds", prerequisites.isEmpty() ? Set.of()
                : prerequisiteService.getMissingRequired(id, email).stream()
                        .map(Course::getCourseId)
                        .collect(Collectors.toSet()));
        model.addAttribute("prerequisiteCandidates",
                canManage ? prerequisiteService.getCandidates(id) : List.of());

        // SCRUM-16: an active entrance exam must be passed before enrolling
        model.addAttribute("entranceExam", examService.getExam(id).orElse(null));
        model.addAttribute("blockedByExam", examService.isBlockedByExam(id, email));
        // SCRUM-18: open answers a teacher still has to grade
        model.addAttribute("examWaiting", email != null && examService.isWaitingForGrading(id, email));
        model.addAttribute("examsToGrade", canManage ? examService.countAttemptsToGrade(id) : 0L);

        model.addAttribute("course", course);
        model.addAttribute("enrolled", enrolled);
        return "course-detail";
    }

    // --- Students in Course (teacher/admin) ---------------------------------

    /** GET /courses/{id}/students (TEACHER/ADMIN) */
    @GetMapping("/{id}/students")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public String courseStudents(@PathVariable Long id, Model model,
                                 Principal principal) {

        userService.ensureApprovedTeacher(principal.getName());
        var course = courseService.getCourseById(id)
                .orElseThrow(() -> new EntityNotFoundException("Course", id));
        courseAccessService.ensureCanManageCourse(course, principal.getName());   // SCRUM-52
        var students = enrollmentService.getStudentsInCourse(id);

        model.addAttribute("course", course);
        model.addAttribute("students", students);
        model.addAttribute("assistantIds", enrollmentService.getAssistantIds(id));   // SCRUM-37
        return "course-students";
    }

    /** SCRUM-37: POST /courses/{id}/students/{studentId}/assistant?assistant=true|false (TEACHER/ADMIN) */
    @PostMapping("/{id}/students/{studentId}/assistant")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public String setAssistant(@PathVariable Long id,
                               @PathVariable Long studentId,
                               @RequestParam(defaultValue = "false") boolean assistant,
                               Principal principal,
                               RedirectAttributes ra) {
        userService.ensureApprovedTeacher(principal.getName());
        var course = courseService.getCourseById(id)
                .orElseThrow(() -> new EntityNotFoundException("Course", id));
        courseAccessService.ensureCanManageCourse(course, principal.getName());

        try {
            enrollmentService.setAssistant(id, studentId, assistant);
            ra.addFlashAttribute("msg", assistant ? "Assistant teacher added." : "Assistant teacher removed.");
        } catch (EntityNotFoundException ex) {
            ra.addFlashAttribute("error", "That student is no longer enrolled in this course.");
        } catch (IllegalArgumentException ex) {
            ra.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/courses/" + id + "/students";
    }

    // --- Enroll / Unenroll (authenticated) ----------------------------------

    /** POST /courses/{id}/enroll (authenticated) */
    @PostMapping("/{id}/enroll")
    public String enroll(@PathVariable("id") Long id,
                         Principal principal,
                         RedirectAttributes ra) {

        var course = courseService.getCourseById(id)
                .orElseThrow(() -> new EntityNotFoundException("Course", id));

        if (!"PUBLISHED".equals(course.getStatus())) {
            ra.addFlashAttribute("error", "This course is not published yet.");
            return "redirect:/courses";
        }

        var email = principal.getName();

        if (enrollmentService.isEnrolled(email, id)) {
            ra.addFlashAttribute("msg", "You’re already enrolled in this course.");
        } else {
            try {
                enrollmentService.enroll(email, id);
                ra.addFlashAttribute("msg", "Enrolled successfully!");
            } catch (EntityDuplicateException ex) {   // audit issue 22: a double click, the other request won
                ra.addFlashAttribute("msg", ex.getMessage());
            } catch (IllegalStateException ex) {   // SCRUM-48, SCRUM-16: prerequisites or exam missing
                ra.addFlashAttribute("error", ex.getMessage());
            }
        }

        return "redirect:/courses/" + id;
    }

    // --- Prerequisites (SCRUM-48): the course's own teacher or an admin --------

    /** POST /courses/{id}/prerequisites (TEACHER/ADMIN) */
    @PostMapping("/{id}/prerequisites")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public String addPrerequisite(@PathVariable Long id,
                                  @RequestParam Long prerequisiteCourseId,
                                  @RequestParam(defaultValue = "false") boolean required,
                                  Principal principal,
                                  RedirectAttributes ra) {
        userService.ensureApprovedTeacher(principal.getName());
        try {
            var link = prerequisiteService.addPrerequisite(id, prerequisiteCourseId, required, principal.getName());
            ra.addFlashAttribute("msg", "\"" + link.getPrerequisiteCourse().getTitle() + "\" added as "
                    + (required ? "a required" : "a recommended") + " prerequisite.");
        } catch (IllegalArgumentException ex) {
            ra.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/courses/" + id;
    }

    /** POST /courses/{id}/prerequisites/{prerequisiteCourseId}/delete (TEACHER/ADMIN) */
    @PostMapping("/{id}/prerequisites/{prerequisiteCourseId}/delete")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public String removePrerequisite(@PathVariable Long id,
                                     @PathVariable Long prerequisiteCourseId,
                                     Principal principal,
                                     RedirectAttributes ra) {
        userService.ensureApprovedTeacher(principal.getName());
        prerequisiteService.removePrerequisite(id, prerequisiteCourseId, principal.getName());
        ra.addFlashAttribute("msg", "Prerequisite removed.");
        return "redirect:/courses/" + id;
    }

    /** POST /courses/{id}/unenroll (authenticated) */
    @PostMapping("/{id}/unenroll")
    public String unenroll(@PathVariable("id") Long id,
                           Principal principal,
                           RedirectAttributes ra) {
        enrollmentService.unenroll(principal.getName(), id);
        ra.addFlashAttribute("msg", "You have been unenrolled.");
        return "redirect:/courses/" + id;
    }

    // --- Certificate (SCRUM-47) ---------------------------------------------

    /** GET /courses/{id}/certificate — PDF for a student who completed and passed the course */
    @GetMapping("/{id:\\d+}/certificate")
    @PreAuthorize("isAuthenticated()")
    public Object downloadCertificate(@PathVariable Long id,
                                      Principal principal,
                                      RedirectAttributes ra) {
        Enrollment enrollment = enrollmentRepository
                .findByStudent_EmailAndCourse_CourseId(principal.getName(), id)
                .orElseThrow(() -> new EntityNotFoundException("Enrollment in course", id));
        if (!certificateService.isEligible(enrollment)) {
            ra.addFlashAttribute("error", "A certificate is available only after you complete and pass the course.");
            return "redirect:/courses/" + id;
        }
        byte[] pdf = certificateService.renderCertificate(enrollment);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(certificateService.fileName(enrollment)).build().toString())
                .body(pdf);
    }

    // --- My Courses (authenticated) -----------------------------------------

    /** GET /courses/my-courses (authenticated) */
    @GetMapping("/my-courses")
    public String myCourses(Model model, Principal principal) {
        model.addAttribute("enrolledCourses", userService.getEnrolledCourses(principal.getName()));
        // SCRUM-47: courses with a certificate to download
        model.addAttribute("certificateCourseIds", enrollmentRepository.findByStudent_Email(principal.getName())
                .stream()
                .filter(certificateService::isEligible)
                .map(e -> e.getCourse().getCourseId())
                .collect(Collectors.toSet()));
        return "my-courses";
    }

    @PostMapping("/{id}/publish")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public String publishCourse(@PathVariable Long id,
                                Principal principal,
                                RedirectAttributes ra) {

        userService.ensureApprovedTeacher(principal.getName());
        courseAccessService.ensureCanManageCourse(courseService.getCourseById(id)
                .orElseThrow(() -> new EntityNotFoundException("Course", id)), principal.getName());   // SCRUM-52

        try {
            courseService.publishCourse(id);
            ra.addFlashAttribute("msg", "Course published successfully!");
        } catch (IllegalStateException ex) {
            ra.addFlashAttribute("error", ex.getMessage());
        }

        return "redirect:/courses/" + id;
    }


    private boolean hasRole(String role) {
        var auth = SecurityContextHolder.getContext().getAuthentication();

        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> role.equals(a.getAuthority()));
    }

    private boolean canManageCourses(Principal principal) {
        if (principal == null) {
            return false;
        }

        if (hasRole("ROLE_ADMIN")) {
            return true;
        }

        if (hasRole("ROLE_TEACHER")) {
            User user = userService.findByEmail(principal.getName());
            return Boolean.TRUE.equals(user.isTeacherApproved());
        }

        return false;
    }

    /** SCRUM-52: ids of the listed courses the user may manage (their own, or all for an admin). */
    private java.util.Set<Long> managedCourseIds(List<Course> courses, Principal principal) {
        if (principal == null) {
            return java.util.Set.of();
        }
        return courses.stream()
                .filter(c -> courseAccessService.canManageCourse(c, principal.getName()))
                .map(Course::getCourseId)
                .collect(java.util.stream.Collectors.toSet());
    }

    private boolean canViewCourse(Course course, Principal principal) {
        if ("PUBLISHED".equals(course.getStatus())) {
            return true;
        }

        return canManageCourses(principal);
    }
}

