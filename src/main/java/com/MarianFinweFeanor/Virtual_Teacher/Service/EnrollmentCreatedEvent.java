package com.MarianFinweFeanor.Virtual_Teacher.Service;

/** SCRUM-46: published by EnrollmentServiceImpl.enroll when a new enrollment is saved. */
public record EnrollmentCreatedEvent(String studentEmail, Long courseId) {
}
