package com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Course;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Enrollment;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

public interface EnrollmentService {

    /**
     * Does nothing when the student is already enrolled.
     *
     * @throws com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityDuplicateException
     *         if another request enrolled the student at the same moment (audit issue 22)
     */
    void enroll(String userEmail, Long courseId);
    void unenroll(String userEmail, Long courseId);
    boolean isEnrolled(String userEmail, Long courseId);

    // for UI badges, etc.
    Set<Long> getEnrolledCourseIds(String userEmail);

    // the one causing the error:
    Set<Course> getEnrolledCourses(String userEmail);


    List<User> getStudentsInCourse(Long courseId);

    /** Audit issue 18: the course's enrolments (student, status, grade), oldest first. */
    List<Enrollment> getEnrollmentsInCourse(Long courseId);

    /** SCRUM-51: the students of the course who were enrolled at the given time. */
    List<User> getStudentsInCourseEnrolledBy(Long courseId, LocalDateTime time);

    void recalculateProgress(Long studentUserId, Long courseId);

    /** Recalculates every enrollment of the course, e.g. after a lecture was deleted. */
    void recalculateProgressForCourse(Long courseId);

    void ensureCanRateCourse(Long studentUserId, Long courseId);

    void ensureStudentEnrolled(String studentEmail, Long courseId);

    /** SCRUM-37: the user ids of the course's assistant teachers. */
    Set<Long> getAssistantIds(Long courseId);

    /**
     * SCRUM-37: makes an enrolled student an assistant teacher of the course, or ends that.
     * The caller checks that the logged-in user manages the course.
     * Throws EntityNotFoundException when the user is not enrolled, and
     * IllegalArgumentException when they are not a student.
     */
    void setAssistant(Long courseId, Long studentUserId, boolean assistant);

    /** A review must have at least this many characters (SCRUM-31). */
    int MIN_REVIEW_LENGTH = 75;

    /** Upper limit, matching the review_text column. */
    int MAX_REVIEW_LENGTH = 1000;

    /**
     * Saves (or replaces) the student's rating of a course.
     * Throws IllegalArgumentException when the rating is not 1-5 or the review is
     * shorter than MIN_REVIEW_LENGTH, and IllegalStateException when the student
     * is not yet allowed to rate (see ensureCanRateCourse).
     */
    void rateCourse(String studentEmail, Long courseId, Integer rating, String reviewText);

    /** Enrollments of the course that carry a rating, newest first. */
    List<Enrollment> getCourseReviews(Long courseId);

    /** Average rating of the course, or null when nobody has rated it yet. */
    Double getAverageRating(Long courseId);


}
