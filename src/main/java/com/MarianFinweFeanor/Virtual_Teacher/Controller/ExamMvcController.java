package com.MarianFinweFeanor.Virtual_Teacher.Controller;

import com.MarianFinweFeanor.Virtual_Teacher.Model.ChoiceQuestion;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Exam;
import com.MarianFinweFeanor.Virtual_Teacher.Model.ExamAnswer;
import com.MarianFinweFeanor.Virtual_Teacher.Model.ExamAttempt;
import com.MarianFinweFeanor.Virtual_Teacher.Model.ExamQuestion;
import com.MarianFinweFeanor.Virtual_Teacher.Model.ExamWindow;
import com.MarianFinweFeanor.Virtual_Teacher.Model.QuestionType;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseAccessService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.ExamService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.UserService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** SCRUM-16: students take a course's entrance exam; its teacher or an admin writes it. */
@Controller
@RequestMapping("/courses/{courseId}/exam")
public class ExamMvcController {

    static final String ANSWER_PREFIX = "question_";
    static final String POINTS_PREFIX = "points_";

    private final ExamService examService;
    private final UserService userService;
    private final CourseAccessService courseAccessService;

    public ExamMvcController(ExamService examService, UserService userService,
                             CourseAccessService courseAccessService) {
        this.examService = examService;
        this.userService = userService;
        this.courseAccessService = courseAccessService;
    }

    // --- Taking the exam (any logged-in user who does not manage the course) ----

    /** GET /courses/{courseId}/exam */
    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public String showExam(@PathVariable Long courseId, Principal principal, Model model) {
        Exam exam = examService.getActiveExam(courseId);
        if (courseAccessService.canManageCourse(exam.getCourse(), principal.getName())) {
            return manageUrl(courseId);
        }
        model.addAttribute("exam", exam);
        model.addAttribute("course", exam.getCourse());
        model.addAttribute("canTake", examService.canTakeExam(courseId, principal.getName()));
        model.addAttribute("waiting", examService.isWaitingForGrading(courseId, principal.getName()));
        model.addAttribute("maxAnswerLength", ExamAnswer.MAX_TEXT_LENGTH);
        model.addAttribute("attempts", examService.getOwnAttempts(courseId, principal.getName()));
        return "exam";
    }

    /** SCRUM-33: null when the exam has no end. */
    record TimeLeft(Long secondsLeft) {
    }

    /**
     * GET /courses/{courseId}/exam/time-left — asked regularly by an open exam page. It
     * notices a changed end time and keeps the login alive during a long exam.
     */
    @GetMapping("/time-left")
    @PreAuthorize("isAuthenticated()")
    @ResponseBody
    public TimeLeft timeLeft(@PathVariable Long courseId) {
        return new TimeLeft(examService.getActiveExam(courseId).getSecondsLeft());
    }

    /** POST /courses/{courseId}/exam — parameters question_{questionId}={optionId or text} */
    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public String submitExam(@PathVariable Long courseId,
                             @RequestParam MultiValueMap<String, String> params,
                             Principal principal,
                             RedirectAttributes ra) {
        try {
            ExamAttempt attempt = examService.submit(courseId, principal.getName(), readAnswers(params));
            if (attempt.isWaitingForGrading()) {   // SCRUM-18
                ra.addFlashAttribute("msg", "Exam submitted. Your teacher will grade the open questions.");
                return "redirect:/courses/" + courseId + "/exam";
            }
            if (attempt.isPassed()) {
                ra.addFlashAttribute("msg", "You passed with " + attempt.getScore() + "%. You can enroll now.");
                return "redirect:/courses/" + courseId;
            }
            ra.addFlashAttribute("error", "You scored " + attempt.getScore() + "%. "
                    + (attempt.getExam().getWindow() == ExamWindow.CLOSED
                            ? "The exam is closed now." : "You can try again."));
        } catch (NumberFormatException ex) {
            ra.addFlashAttribute("error", "The answers could not be read. Please try again.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            ra.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/courses/" + courseId + "/exam";
    }

    private static Map<Long, List<String>> readAnswers(MultiValueMap<String, String> params) {
        Map<Long, List<String>> answers = new HashMap<>();
        params.forEach((name, values) -> {
            if (name.startsWith(ANSWER_PREFIX)) {
                answers.put(Long.valueOf(name.substring(ANSWER_PREFIX.length())), values);
            }
        });
        return answers;
    }

    // --- Managing the exam (the course's own teacher or an admin) ----------------

    /** GET /courses/{courseId}/exam/manage (TEACHER/ADMIN) */
    @GetMapping("/manage")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public String manageExam(@PathVariable Long courseId, Principal principal, Model model) {
        userService.ensureApprovedTeacher(principal.getName());
        Exam exam = examService.getManagedExam(courseId, principal.getName());
        model.addAttribute("exam", exam);
        model.addAttribute("course", exam.getCourse());
        model.addAttribute("locked", examService.hasAttempts(courseId));
        model.addAttribute("toGrade", examService.countAttemptsToGrade(courseId));   // SCRUM-18
        model.addAttribute("questionTypes", QuestionType.values());
        model.addAttribute("maxOptions", ChoiceQuestion.MAX_OPTIONS);
        model.addAttribute("minOptions", ChoiceQuestion.MIN_OPTIONS);
        model.addAttribute("maxPoints", ExamQuestion.MAX_POINTS);
        model.addAttribute("maxTextLength", ExamQuestion.MAX_TEXT_LENGTH);
        return "exam-manage";
    }

    /** POST /courses/{courseId}/exam/manage (TEACHER/ADMIN): minimum grade, times and on/off */
    @PostMapping("/manage")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public String saveSettings(@PathVariable Long courseId,
                               @RequestParam(required = false) Double minimumGrade,
                               @RequestParam(required = false)
                               @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime opensAt,
                               @RequestParam(required = false)
                               @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime closesAt,
                               @RequestParam(defaultValue = "false") boolean active,
                               Principal principal,
                               RedirectAttributes ra) {
        userService.ensureApprovedTeacher(principal.getName());
        try {
            examService.saveSettings(courseId, principal.getName(), minimumGrade, opensAt, closesAt, active);
            ra.addFlashAttribute("msg", active
                    ? "Saved. Students must now pass the exam before enrolling."
                    : "Saved. The exam is not required.");
        } catch (IllegalArgumentException ex) {
            ra.addFlashAttribute("error", ex.getMessage());
        }
        return manageUrl(courseId);
    }

    /** POST /courses/{courseId}/exam/manage/questions (TEACHER/ADMIN) */
    @PostMapping("/manage/questions")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public String addQuestion(@PathVariable Long courseId,
                              @RequestParam(defaultValue = "MCQ") QuestionType type,
                              @RequestParam(required = false) String text,
                              @RequestParam(required = false) Integer points,
                              @RequestParam(required = false) List<Integer> correctOption,
                              // read from the map: a List<String> parameter would split one value at its commas
                              @RequestParam MultiValueMap<String, String> params,
                              Principal principal,
                              RedirectAttributes ra) {
        userService.ensureApprovedTeacher(principal.getName());
        try {
            examService.addQuestion(courseId, principal.getName(), type, text, points,
                    params.getOrDefault("option", List.of()), correctOption);
            ra.addFlashAttribute("msg", "Question added.");
        } catch (IllegalArgumentException ex) {
            ra.addFlashAttribute("error", ex.getMessage());
        }
        return manageUrl(courseId);
    }

    /** POST /courses/{courseId}/exam/manage/questions/{questionId}/delete (TEACHER/ADMIN) */
    @PostMapping("/manage/questions/{questionId}/delete")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public String deleteQuestion(@PathVariable Long courseId,
                                 @PathVariable Long questionId,
                                 Principal principal,
                                 RedirectAttributes ra) {
        userService.ensureApprovedTeacher(principal.getName());
        try {
            examService.deleteQuestion(courseId, questionId, principal.getName());
            ra.addFlashAttribute("msg", "Question removed.");
        } catch (IllegalArgumentException ex) {
            ra.addFlashAttribute("error", ex.getMessage());
        }
        return manageUrl(courseId);
    }

    // --- Grading open answers (SCRUM-18) -------------------------------------------

    /** GET /courses/{courseId}/exam/manage/grading (TEACHER/ADMIN) */
    @GetMapping("/manage/grading")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public String showGrading(@PathVariable Long courseId, Principal principal, Model model) {
        userService.ensureApprovedTeacher(principal.getName());
        model.addAttribute("attempts", examService.getAttemptsToGrade(courseId, principal.getName()));
        model.addAttribute("course", examService.getManagedExam(courseId, principal.getName()).getCourse());
        return "exam-grading";
    }

    /** POST /courses/{courseId}/exam/manage/grading/{attemptId} (TEACHER/ADMIN) — parameters points_{answerId} */
    @PostMapping("/manage/grading/{attemptId}")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public String gradeAttempt(@PathVariable Long courseId,
                               @PathVariable Long attemptId,
                               @RequestParam Map<String, String> params,
                               Principal principal,
                               RedirectAttributes ra) {
        userService.ensureApprovedTeacher(principal.getName());
        try {
            Map<Long, Double> points = new HashMap<>();
            params.forEach((name, value) -> {
                if (name.startsWith(POINTS_PREFIX)) {
                    points.put(Long.valueOf(name.substring(POINTS_PREFIX.length())), Double.valueOf(value));
                }
            });
            ExamAttempt attempt = examService.gradeAttempt(courseId, attemptId, principal.getName(), points);
            ra.addFlashAttribute("msg", "Graded: " + attempt.getScore() + "%, "
                    + (attempt.isPassed() ? "passed." : "not passed."));
        } catch (NumberFormatException ex) {
            ra.addFlashAttribute("error", "Points must be numbers.");
        } catch (IllegalArgumentException ex) {
            ra.addFlashAttribute("error", ex.getMessage());
        }
        return manageUrl(courseId) + "/grading";
    }

    private static String manageUrl(Long courseId) {
        return "redirect:/courses/" + courseId + "/exam/manage";
    }
}
