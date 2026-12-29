package com.MarianFinweFeanor.Virtual_Teacher.Controller.RestController;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Course;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Lecture;
import com.MarianFinweFeanor.Virtual_Teacher.Model.LectureResponse;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseAccessService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.LectureService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.UserService;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/lectures")
public class LecturesRestController {
    private final LectureService lectureService;
    private final CourseService courseService;               // SCRUM-52
    private final CourseAccessService courseAccessService;   // SCRUM-52
    private final UserService userService;                   // audit issue 23

    @Autowired
    public LecturesRestController(LectureService lectureService,
                                  CourseService courseService,
                                  CourseAccessService courseAccessService,
                                  UserService userService) {
        this.lectureService = lectureService;
        this.courseService = courseService;
        this.courseAccessService = courseAccessService;
        this.userService = userService;
    }
    // Audit issue 16: every endpoint answers LectureResponse, never the entity
    @GetMapping
    public List<LectureResponse> getAllLectures(Principal principal) {
        ensureApprovedTeacher(principal);
        return lectureService.getAllLectures().stream().map(LectureResponse::from).toList();
    }
    @GetMapping("/{id}")
    public LectureResponse getLectureById(@PathVariable Long id, Principal principal) {
        ensureApprovedTeacher(principal);
        return lectureService.getLecturesById(id).map(LectureResponse::from).orElseThrow(()->new ResponseStatusException(
                org.springframework.http.HttpStatus.NOT_FOUND, String.format("Lecture with id %d not found", id)));
    }
    @PostMapping
    public LectureResponse createLecture(@Valid @RequestBody Lecture lecture, Principal principal) {
        // SCRUM-52: only into a course the caller manages
        Long courseId = lecture.getCourse() == null ? null : lecture.getCourse().getCourseId();
        if (courseId == null) {
            throw new IllegalArgumentException("A lecture needs a course");
        }
        Course course = courseService.getCourseById(courseId)
                .orElseThrow(() -> new EntityNotFoundException("Course", courseId));
        courseAccessService.ensureCanManageCourse(course, emailOf(principal));
        // SCRUM-54: invalid input (IllegalArgumentException, failed @Valid) answers 400 through
        // GlobalRestExceptionHandler instead of being turned into a 500 here
        return LectureResponse.from(lectureService.createLectures(lecture));

    }
    @PutMapping("/{id}")
    public LectureResponse updateLecture(@PathVariable Long id, @Valid @RequestBody Lecture updatedLecture,
                                 Principal principal) {
        ensureCanManageLecture(id, principal);   // SCRUM-52
        return LectureResponse.from(lectureService.updateLecture(id, updatedLecture));   // SCRUM-54: errors via the handler
    }
    @DeleteMapping("/{id}")
    public void deleteLecture(@PathVariable Long id, Principal principal) {
        ensureCanManageLecture(id, principal);   // SCRUM-52
        try {
            lectureService.delete(id);
        } catch (Exception e) {
            throw new ResponseStatusException(
                    org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR, "Error deleting lecture", e);
        }
    }

    /** SCRUM-52: only the course's own teacher or an admin changes its lectures. */
    private void ensureCanManageLecture(Long lectureId, Principal principal) {
        Lecture lecture = lectureService.getLecturesById(lectureId)
                .orElseThrow(() -> new EntityNotFoundException("Lecture", lectureId));
        courseAccessService.ensureCanManageCourse(lecture.getCourse(), emailOf(principal));
    }

    /** Audit issue 23: anyone can register as a teacher, so the TEACHER role alone may not read the videos. */
    private void ensureApprovedTeacher(Principal principal) {
        userService.ensureApprovedTeacher(principal.getName());
    }

    private static String emailOf(Principal principal) {
        return principal == null ? null : principal.getName();
    }
}
