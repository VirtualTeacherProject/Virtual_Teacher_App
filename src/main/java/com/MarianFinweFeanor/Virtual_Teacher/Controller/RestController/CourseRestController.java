package com.MarianFinweFeanor.Virtual_Teacher.Controller.RestController;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Course;
import com.MarianFinweFeanor.Virtual_Teacher.Model.CourseResponse;
import com.MarianFinweFeanor.Virtual_Teacher.Model.EnrolledStudentResponse;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseAccessService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.EnrollmentService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.UserService;
import jakarta.validation.Valid;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

import static org.springframework.http.ResponseEntity.ok;

@RestController
@RequestMapping("/api/courses")
public class CourseRestController {

    private final CourseService courseService;
    private final CourseAccessService courseAccessService;
    private final UserService userService;
    private final EnrollmentService enrollmentService;

    @Autowired
    public CourseRestController(CourseService courseService,
                                CourseAccessService courseAccessService,
                                UserService userService,
                                EnrollmentService enrollmentService) {
        this.courseService = courseService;
        this.courseAccessService = courseAccessService;
        this.userService = userService;
        this.enrollmentService = enrollmentService;
    }

    /**
     * Creates a draft course owned by the caller (issue 11, found in SCRUM-52):
     * a teacher cannot create a course for another teacher; only an admin may name one.
     * Approved teachers and admins only.
     */
    @PostMapping
    public ResponseEntity<CourseResponse> createCourse(@Valid @RequestBody Course course, Principal principal) {
        userService.ensureApprovedTeacher(principal.getName());
        Course saved = courseService.createCourseAs(course, principal.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(CourseResponse.from(saved));   // issue 19
    }

    // SCRUM-22: same visibility as the /courses page — published courses,
    // plus the caller's own drafts if they can manage courses.
    @GetMapping
    public ResponseEntity<List<CourseResponse>> getAllCourses(Principal principal) {
        String email = principal == null ? null : principal.getName();
        boolean canManage = courseAccessService.canManageCourses(email);
        return ok(courseService.getVisibleCourses(email, canManage).stream()
                .map(CourseResponse::from)   // issue 19
                .toList());
    }

    // SCRUM-22: a draft the caller may not view answers 404, like a missing course.
    @GetMapping("/{id}")
    public ResponseEntity<CourseResponse> getCourseById(@PathVariable Long id, Principal principal) {
        String email = principal == null ? null : principal.getName();
        return courseService.getCourseById(id)
                .filter(course -> courseAccessService.canViewCourse(course, email))
                .map(course -> ResponseEntity.ok(CourseResponse.from(course)))   // issue 19
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Audit issue 18: the students enrolled in a course, for the course's own teacher or an
     * admin (same rule as the /courses/{id}/students page). Unknown course: 404; anyone else: 403.
     */
    @GetMapping("/{id}/students")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public ResponseEntity<List<EnrolledStudentResponse>> getCourseStudents(@PathVariable Long id,
                                                                           Principal principal) {
        userService.ensureApprovedTeacher(principal.getName());
        ensureCanManage(id, principal);
        return ok(enrollmentService.getEnrollmentsInCourse(id).stream()
                .map(EnrolledStudentResponse::from)
                .toList());
    }

    // Delete a course by ID
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteCourse(@PathVariable Long id, Principal principal) {
        ensureCanManage(id, principal);   // SCRUM-52
        courseService.deleteCourse(id);
        return ResponseEntity.noContent().build();


    }
    @PutMapping("/{id}")
    public ResponseEntity<CourseResponse> updateCourse(@PathVariable Long id, @RequestBody Course updatedCourse,
                                                       Principal principal) {
        ensureCanManage(id, principal);   // SCRUM-52
        Course course = courseService.updateCourse(id, updatedCourse);
        return ResponseEntity.ok(CourseResponse.from(course));   // issue 19
    }

    /** SCRUM-52: only the course's own teacher or an admin changes or deletes it. */
    private void ensureCanManage(Long courseId, Principal principal) {
        Course course = courseService.getCourseById(courseId)
                .orElseThrow(() -> new EntityNotFoundException("Course", courseId));
        courseAccessService.ensureCanManageCourse(course, principal == null ? null : principal.getName());
    }
}
