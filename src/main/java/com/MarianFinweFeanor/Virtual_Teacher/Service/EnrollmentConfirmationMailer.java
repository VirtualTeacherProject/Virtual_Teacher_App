package com.MarianFinweFeanor.Virtual_Teacher.Service;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Course;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Lecture;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.CourseRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.LectureRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.MailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

/**
 * SCRUM-46: emails a confirmation with the essential course information after
 * an enrollment is saved. Runs only after the enrollment's transaction commits
 * (nothing is sent for a rolled-back enrollment) and in the background; any
 * failure is logged and never affects the enrollment.
 */
@Component
public class EnrollmentConfirmationMailer {

    private static final Logger log = LoggerFactory.getLogger(EnrollmentConfirmationMailer.class);
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final UserRepository userRepository;
    private final CourseRepository courseRepository;
    private final LectureRepository lectureRepository;
    private final MailService mailService;
    private final String baseUrl;

    public EnrollmentConfirmationMailer(UserRepository userRepository,
                                        CourseRepository courseRepository,
                                        LectureRepository lectureRepository,
                                        MailService mailService,
                                        @Value("${app.base-url:http://localhost:8080}") String baseUrl) {
        this.userRepository = userRepository;
        this.courseRepository = courseRepository;
        this.lectureRepository = lectureRepository;
        this.mailService = mailService;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void onEnrollmentCreated(EnrollmentCreatedEvent event) {
        try {
            Optional<User> student = userRepository.findByEmail(event.studentEmail());
            Optional<Course> course = courseRepository.findById(event.courseId());
            if (student.isEmpty() || course.isEmpty()) {
                log.warn("Enrollment confirmation not sent: user {} or course {} no longer exists",
                        event.studentEmail(), event.courseId());
                return;
            }
            List<Lecture> lectures = lectureRepository
                    .findAllByCourse_CourseIdOrderByLectureOrderAscLectureIdAsc(event.courseId());
            String subject = "You are enrolled in " + course.get().getTitle();
            boolean sent = mailService.send(student.get().getEmail(), subject,
                    buildText(student.get(), course.get(), lectures));
            if (!sent) {
                log.warn("Enrollment confirmation for course {} could not be sent to {}",
                        event.courseId(), event.studentEmail());
            }
        } catch (RuntimeException e) {
            log.warn("Enrollment confirmation for course {} to {} failed: {}",
                    event.courseId(), event.studentEmail(), e.getMessage());
        }
    }

    String buildText(User student, Course course, List<Lecture> lectures) {
        StringBuilder sb = new StringBuilder();
        sb.append("Hello ").append(displayName(student)).append(",\n\n")
          .append("You are now enrolled in \"").append(course.getTitle()).append("\".\n\n")
          .append("Course details\n")
          .append("  Topic: ").append(orDash(course.getTopic())).append('\n')
          .append("  Teacher: ").append(course.getTeacher() == null ? "-" : displayName(course.getTeacher())).append('\n')
          .append("  Start date: ").append(course.getStartDate() == null ? "-" : DATE_TIME.format(course.getStartDate())).append('\n')
          .append("  Course page: ").append(baseUrl).append("/courses/").append(course.getCourseId()).append("\n\n")
          .append("How to complete the course\n")
          .append("  Passing grade: ").append(formatGrade(course.getPassingGrade())).append('\n')
          .append("  Lectures must be completed in order: ").append(course.isLecturesInOrder() ? "yes" : "no").append('\n')
          .append("  Attendance required: ").append(course.isAttendanceRequired() ? "yes" : "no").append("\n\n");

        if (lectures.isEmpty()) {
            sb.append("Lectures: none published yet.\n");
        } else {
            sb.append("Lectures (").append(lectures.size()).append(")\n");
            for (int i = 0; i < lectures.size(); i++) {
                Lecture l = lectures.get(i);
                sb.append("  ").append(i + 1).append(". ").append(l.getTitle());
                if (l.isLive() && l.getLiveStart() != null) {
                    sb.append(" (live, ").append(DATE_TIME.format(l.getLiveStart())).append(')');
                }
                sb.append('\n');
            }
        }
        sb.append("\nGood luck!\nVirtual Teacher\n");
        return sb.toString();
    }

    private static String displayName(User user) {
        String name = (orEmpty(user.getFirstName()) + " " + orEmpty(user.getLastName())).trim();
        return name.isEmpty() ? user.getEmail() : name;
    }

    private static String formatGrade(Double grade) {
        if (grade == null) grade = 50.0;   // same default as EnrollmentServiceImpl.ensureCanRateCourse
        return grade == Math.floor(grade) ? String.valueOf(grade.longValue()) : String.valueOf(grade);
    }

    private static String orEmpty(String s) { return s == null ? "" : s; }

    private static String orDash(String s) { return s == null || s.isBlank() ? "-" : s; }
}
