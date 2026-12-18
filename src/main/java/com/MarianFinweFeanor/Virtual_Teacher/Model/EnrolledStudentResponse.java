package com.MarianFinweFeanor.Virtual_Teacher.Model;

import java.time.LocalDateTime;

/**
 * Audit issue 18: one row of GET /api/courses/{id}/students. Only what the course's
 * teacher needs about an enrolment, never the User or Enrollment entity.
 */
public record EnrolledStudentResponse(
        Long userId,
        String firstName,
        String lastName,
        String email,
        Enrollment.CompletionStatus completionStatus,
        Double averageGrade,
        LocalDateTime enrolledAt)
{

    public static EnrolledStudentResponse from(Enrollment enrollment) {
        User student = enrollment.getStudent();
        return new EnrolledStudentResponse(
                student.getUserId(),
                student.getFirstName(),
                student.getLastName(),
                student.getEmail(),
                enrollment.getCompletionStatus(),
                enrollment.getAverageGrade(),
                enrollment.getEnrolledAt());
    }
}
