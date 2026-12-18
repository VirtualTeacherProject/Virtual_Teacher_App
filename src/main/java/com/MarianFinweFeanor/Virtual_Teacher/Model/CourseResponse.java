package com.MarianFinweFeanor.Virtual_Teacher.Model;

import java.time.LocalDateTime;

/**
 * Audit issue 19: what /api/courses returns. The course's teacher is reduced to id and
 * name, so the JSON no longer carries the teacher's email, role, account status or
 * approval flags to every logged-in user (the web pages do not show them either).
 */
public record CourseResponse(
        Long courseId,
        String title,
        String topic,
        String description,
        Double passingGrade,
        LocalDateTime startDate,
        String status,
        boolean attendanceRequired,
        boolean lecturesInOrder,
        TeacherSummary teacher)
{

    /** The public part of a course's teacher. */
    public record TeacherSummary(Long userId, String firstName, String lastName) {

        static TeacherSummary from(User teacher) {
            return teacher == null ? null
                    : new TeacherSummary(teacher.getUserId(), teacher.getFirstName(), teacher.getLastName());
        }
    }

    public static CourseResponse from(Course course) {
        return new CourseResponse(
                course.getCourseId(),
                course.getTitle(),
                course.getTopic(),
                course.getDescription(),
                course.getPassingGrade(),
                course.getStartDate(),
                course.getStatus(),
                course.isAttendanceRequired(),
                course.isLecturesInOrder(),
                TeacherSummary.from(course.getTeacher()));
    }
}
