package com.MarianFinweFeanor.Virtual_Teacher.Service;

/** SCRUM-47: published by EnrollmentServiceImpl.recalculateProgress when a student completes and passes a course. */
public record CourseCompletedEvent(String studentEmail, Long courseId) {
}
