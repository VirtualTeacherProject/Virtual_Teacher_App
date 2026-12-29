package com.MarianFinweFeanor.Virtual_Teacher.Service;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Course;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Enrollment;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Model.UserRole;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.EnrollmentRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CourseAccessService;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class CourseAccessServiceImpl implements CourseAccessService {

    private static final String PUBLISHED = "PUBLISHED";

    private final UserRepository userRepository;
    private final EnrollmentRepository enrollmentRepository;

    @Autowired
    public CourseAccessServiceImpl(UserRepository userRepository,
                                   EnrollmentRepository enrollmentRepository) {
        this.userRepository = userRepository;
        this.enrollmentRepository = enrollmentRepository;
    }

    @Override
    public boolean canManageCourses(String userEmail) {
        if (userEmail == null) {
            return false;
        }

        User user = userRepository.findByEmail(userEmail).orElse(null);
        if (user == null) {
            return false;
        }

        if (user.getRole() == UserRole.ADMIN) {
            return true;
        }

        return user.getRole() == UserRole.TEACHER && user.isTeacherApproved();
    }

    @Override
    public boolean canViewCourse(Course course, String userEmail) {
        if (course == null) {
            return false;
        }

        return isPublished(course) || canManageCourses(userEmail);
    }

    @Override
    public boolean canAccessCourseContent(Course course, String userEmail) {
        if (course == null || userEmail == null) {
            return false;
        }

        if (canManageCourses(userEmail)) {
            return true;
        }

        return isPublished(course)
                && enrollmentRepository.existsByStudent_EmailAndCourse_CourseId(
                        userEmail, course.getCourseId());
    }

    @Override
    public void ensureCanViewCourse(Course course, String userEmail) {
        if (!canViewCourse(course, userEmail)) {
            // Same answer as a missing course, so drafts are not revealed.
            throw new EntityNotFoundException(
                    "Course",
                    course == null || course.getCourseId() == null ? 0L : course.getCourseId());
        }
    }

    @Override
    public boolean canManageCourse(Course course, String userEmail) {
        if (course == null || userEmail == null) {
            return false;
        }

        User user = userRepository.findByEmail(userEmail).orElse(null);
        if (user == null) {
            return false;
        }

        if (user.getRole() == UserRole.ADMIN) {
            return true;
        }

        // SCRUM-52: an approved teacher manages only their own courses
        return user.getRole() == UserRole.TEACHER
                && user.isTeacherApproved()
                && course.getTeacher() != null
                && userEmail.equalsIgnoreCase(course.getTeacher().getEmail());
    }

    @Override
    public void ensureCanManageCourse(Course course, String userEmail) {
        if (!canManageCourse(course, userEmail)) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Only the course's teacher or an admin can do this.");
        }
    }

    @Override
    public boolean canEditCourseContent(Course course, String userEmail) {
        return canManageCourse(course, userEmail) || isAssistant(course, userEmail);
    }

    @Override
    public void ensureCanEditCourseContent(Course course, String userEmail) {
        if (!canEditCourseContent(course, userEmail)) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Only the course's teacher, its assistants or an admin can do this.");
        }
    }

    /** SCRUM-37 */
    private boolean isAssistant(Course course, String userEmail) {
        return course != null && userEmail != null && isPublished(course)
                && enrollmentRepository.findByStudent_EmailAndCourse_CourseId(userEmail, course.getCourseId())
                        .filter(Enrollment::isAssistant)
                        .filter(e -> e.getStudent().getRole() == UserRole.STUDENT)
                        .isPresent();
    }

    private boolean isPublished(Course course) {
        return PUBLISHED.equals(course.getStatus());
    }
}
