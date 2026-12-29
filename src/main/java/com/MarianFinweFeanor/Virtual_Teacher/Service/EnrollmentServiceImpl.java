package com.MarianFinweFeanor.Virtual_Teacher.Service;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Course;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Enrollment;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Model.UserRole;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.*;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CertificateService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CoursePrerequisiteService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.EnrollmentService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.ExamService;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityDuplicateException;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional
public class EnrollmentServiceImpl implements EnrollmentService {

    private final EnrollmentRepository enrollmentRepo;
    private final UserRepository userRepo;
    private final CourseRepository courseRepo;
    private final AssignmentRepository assignmentRepo;
    private final LectureRepository lectureRepository;
    private final LectureProgressRepository progressRepository;   // SCRUM-51 part B
    private final CoursePrerequisiteService prerequisiteService;  // SCRUM-48
    private final ApplicationEventPublisher eventPublisher;       // SCRUM-46
    private final CertificateService certificateService;          // SCRUM-47
    private final ExamService examService;                        // SCRUM-16

    @Autowired
    public EnrollmentServiceImpl(EnrollmentRepository enrollmentRepo,
                                 UserRepository userRepo,
                                 AssignmentRepository assignmentRepo,
                                 LectureRepository lectureRepository,
                                 CourseRepository courseRepo,
                                 LectureProgressRepository progressRepository,
                                 CoursePrerequisiteService prerequisiteService,
                                 ApplicationEventPublisher eventPublisher,
                                 CertificateService certificateService,
                                 ExamService examService) {
        this.enrollmentRepo = enrollmentRepo;
        this.userRepo       = userRepo;
        this.courseRepo     = courseRepo;
        this.assignmentRepo = assignmentRepo;
        this.lectureRepository = lectureRepository;
        this.progressRepository = progressRepository;
        this.prerequisiteService = prerequisiteService;
        this.eventPublisher = eventPublisher;
        this.certificateService = certificateService;
        this.examService = examService;
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Long> getEnrolledCourseIds(String userEmail) {
        //return enrollmentRepo.findEnrolledCourseIdsByEmail(userEmail);

        return enrollmentRepo.findByStudent_Email(userEmail).stream()
                .map(e -> e.getCourse().getCourseId())
                .collect(Collectors.toSet());
    }

    @Override
    public void ensureStudentEnrolled(String studentEmail, Long courseId) {
        enrollmentRepo.findByStudent_EmailAndCourse_CourseId(studentEmail, courseId)
                .orElseThrow(() -> new IllegalStateException("You must be enrolled in this course to comment."));
    }
    // add later for if student was dropped


    @Override
    @Transactional(readOnly = true)
    public Set<Course> getEnrolledCourses(String userEmail) {
        return enrollmentRepo.findByStudent_Email(userEmail)
                .stream()
                .map(Enrollment::getCourse)
                .collect(java.util.stream.Collectors.toCollection(java.util.LinkedHashSet::new));
    }

    @Override
    @Transactional(readOnly = true)
    public List<User> getStudentsInCourse(Long courseId) {
        return enrollmentRepo.findStudentsByCourseId(courseId);
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Long> getAssistantIds(Long courseId) {
        return enrollmentRepo.findByCourse_CourseId(courseId).stream()
                .filter(Enrollment::isAssistant)
                .map(e -> e.getStudent().getUserId())
                .collect(Collectors.toSet());
    }

    @Override
    public void setAssistant(Long courseId, Long studentUserId, boolean assistant) {
        Enrollment enrollment = enrollmentRepo.findByStudent_UserIdAndCourse_CourseId(studentUserId, courseId)
                .orElseThrow(() -> enrollmentNotFound(studentUserId, courseId));
        if (assistant && enrollment.getStudent().getRole() != UserRole.STUDENT) {
            throw new IllegalArgumentException("Only a student can be an assistant teacher.");
        }
        enrollment.setAssistant(assistant);
        enrollmentRepo.save(enrollment);
    }

    @Override
    public List<Enrollment> getEnrollmentsInCourse(Long courseId) {
        return enrollmentRepo.findByCourse_CourseIdOrderByEnrolledAtAsc(courseId);
    }

    @Override
    public List<User> getStudentsInCourseEnrolledBy(Long courseId, LocalDateTime time) {
        return enrollmentRepo.findStudentsByCourseIdEnrolledBy(courseId, time);
    }

    /** Audit issue 7: a missing enrolment answers 404 (EntityNotFoundException), not 500. */
    private static EntityNotFoundException enrollmentNotFound(Long studentUserId, Long courseId) {
        return new EntityNotFoundException("Enrollment of user " + studentUserId, "course " + courseId);
    }

    @Override
    public void recalculateProgress(Long studentUserId, Long courseId) {

        Enrollment enrollment = enrollmentRepo.findByStudent_UserIdAndCourse_CourseId
                (studentUserId, courseId).orElseThrow(() -> enrollmentNotFound(studentUserId, courseId));
        boolean wasEligibleForCertificate = certificateService.isEligible(enrollment);   // SCRUM-47

        // 1) Average grade for course (null if no graded submissions yet)
        Double avg = assignmentRepo.avgGradeForCourse(studentUserId, courseId);
        enrollment.setAverageGrade(avg);

        // 2) Completion status (SCRUM-51 part B): every lecture is marked as finished
        //    and, when it has an assignment, graded.
        long totalLectures = lectureRepository.countLecturesByCourseId(courseId);
        long completedLectures = progressRepository.countCompleted(studentUserId, courseId);

        Enrollment.CompletionStatus status;

        if (totalLectures == 0)
        {
            status = Enrollment.CompletionStatus.IN_PROGRESS;
        }
        else if (completedLectures >= totalLectures)
        {
            status = Enrollment.CompletionStatus.COMPLETED;
        }
        else
        {
            status = Enrollment.CompletionStatus.IN_PROGRESS;
        }

        // SCRUM-47: remember when the course was completed (the certificate's date)
        if (status == Enrollment.CompletionStatus.COMPLETED) {
            if (enrollment.getCompletedAt() == null) {
                enrollment.setCompletedAt(LocalDateTime.now());
            }
        } else {
            enrollment.setCompletedAt(null);
        }
        enrollment.setCompletionStatus(status);

        enrollmentRepo.save(enrollment);

        // SCRUM-47: email the certificate once, when the student first completes and passes
        if (!wasEligibleForCertificate && certificateService.isEligible(enrollment)) {
            eventPublisher.publishEvent(new CourseCompletedEvent(enrollment.getStudent().getEmail(), courseId));
        }

    }

    @Override
    public void recalculateProgressForCourse(Long courseId) {
        for (Enrollment enrollment : enrollmentRepo.findByCourse_CourseId(courseId)) {
            recalculateProgress(enrollment.getStudent().getUserId(), courseId);
        }
    }

    @Override
    public void ensureCanRateCourse(Long studentUserId, Long courseId) {
        Enrollment e = enrollmentRepo.findByStudent_UserIdAndCourse_CourseId(studentUserId, courseId)
                .orElseThrow(() -> enrollmentNotFound(studentUserId, courseId));

        // SCRUM-51 part B: a course without assignments has no grade; completing it is enough.
        boolean hasAssignments =
                lectureRepository.countByCourse_CourseIdAndAssignmentRequiredTrue(courseId) > 0;

        if (e.getAverageGrade() == null && hasAssignments) {
            throw new IllegalStateException("You can rate only after your course grade is calculated.");
        }

        if (e.getCompletionStatus() != Enrollment.CompletionStatus.COMPLETED) {
            throw new IllegalStateException("You can rate only after completing all lectures.");
        }

        double passingGrade = e.getCourse().getPassingGrade() != null
                ? e.getCourse().getPassingGrade()
                : 50.0;

            if (e.getAverageGrade() != null && e.getAverageGrade() < passingGrade) {
                throw new IllegalStateException("Your grade is: " + e.getAverageGrade() +  " you can rate only after passing the course.");
            }
    }

    @Override
    public void rateCourse(String studentEmail, Long courseId, Integer rating, String reviewText) {
        Enrollment e = enrollmentRepo.findByStudent_EmailAndCourse_CourseId(studentEmail, courseId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Enrollment for user", studentEmail + " & course " + courseId));

        if (rating == null || rating < 1 || rating > 5) {
            throw new IllegalArgumentException("Rating must be between 1 and 5.");
        }

        String review = reviewText == null ? "" : reviewText.trim();

        if (review.length() < MIN_REVIEW_LENGTH) {
            throw new IllegalArgumentException(
                    "Please write a review of at least " + MIN_REVIEW_LENGTH
                            + " characters (you wrote " + review.length() + ").");
        }

        if (review.length() > MAX_REVIEW_LENGTH) {
            throw new IllegalArgumentException(
                    "A review can have at most " + MAX_REVIEW_LENGTH + " characters.");
        }

        ensureCanRateCourse(e.getStudent().getUserId(), courseId);

        e.setRating(rating);
        e.setReviewText(review);
        e.setRatedAt(LocalDateTime.now());
        enrollmentRepo.save(e);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Enrollment> getCourseReviews(Long courseId) {
        return enrollmentRepo.findByCourse_CourseIdAndRatingIsNotNullOrderByRatedAtDesc(courseId);
    }

    @Override
    @Transactional(readOnly = true)
    public Double getAverageRating(Long courseId) {
        return enrollmentRepo.averageRatingForCourse(courseId);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isEnrolled(String userEmail, Long courseId) {
        return enrollmentRepo.existsByStudent_EmailAndCourse_CourseId(userEmail, courseId);
    }

    @Override
    public void enroll(String userEmail, Long courseId) {
        if (isEnrolled(userEmail, courseId)) return; // already enrolled

        User user = userRepo.findByEmail(userEmail)
                .orElseThrow(() -> new EntityNotFoundException("User", userEmail));
        Course course = courseRepo.findById(courseId)
                .orElseThrow(() -> new EntityNotFoundException("Course", courseId));

        // SCRUM-48: required prerequisite courses must be completed first
        prerequisiteService.ensurePrerequisitesMet(userEmail, courseId);
        // SCRUM-16: and the entrance exam passed, if the course requires one
        examService.ensureExamPassed(userEmail, courseId);

        Enrollment e = new Enrollment();
        e.setStudent(user);
        e.setCourse(course);
        e.setCompletionStatus(Enrollment.CompletionStatus.IN_PROGRESS);  // defaults; adjust to your enum/strings
        e.setAverageGrade(null);

        saveNew(e);

        // SCRUM-46: confirmation email, sent after commit by EnrollmentConfirmationMailer
        eventPublisher.publishEvent(new EnrollmentCreatedEvent(user.getEmail(), courseId));
    }

    /**
     * Audit issue 22: two requests at once (a double click) both pass the isEnrolled check; the
     * unique constraint then refuses the second insert. The insert runs in save, not at commit,
     * because the id is generated by the database.
     */
    private void saveNew(Enrollment enrollment) {
        try {
            enrollmentRepo.save(enrollment);
        } catch (DataIntegrityViolationException ex) {
            String reason = String.valueOf(ex.getMostSpecificCause().getMessage()).toLowerCase(Locale.ROOT);
            if (reason.contains(Enrollment.UNIQUE_STUDENT_COURSE)) {
                throw new EntityDuplicateException("You’re already enrolled in this course.");
            }
            throw ex;   // something else, such as a course deleted at this moment
        }
    }

    @Override
    public void unenroll(String userEmail, Long courseId) {
        Enrollment e = enrollmentRepo.findByStudent_EmailAndCourse_CourseId(userEmail, courseId)
                .orElseThrow(() -> new EntityNotFoundException("Enrollment for user", userEmail + " & course " + courseId));
        enrollmentRepo.delete(e);
    }
}
