package com.MarianFinweFeanor.Virtual_Teacher.Model;

import java.time.LocalDateTime;

/**
 * Audit issue 16: what /api/lectures returns. The entity's course is reduced to its id and
 * title, so the JSON no longer follows course -> students -> courses without end.
 */
public record LectureResponse(
        Long lectureId,
        String title,
        String description,
        String videoUrl,
        String assignmentFilePath,
        Long courseId,
        String courseTitle,
        Integer lectureOrder,
        boolean assignmentRequired,
        boolean live,
        LocalDateTime liveStart,
        String meetingUrl)
{

    public static LectureResponse from(Lecture lecture) {
        Course course = lecture.getCourse();
        return new LectureResponse(
                lecture.getLectureId(),
                lecture.getTitle(),
                lecture.getDescription(),
                lecture.getVideoUrl(),
                lecture.getAssignmentFilePath(),
                course == null ? null : course.getCourseId(),
                course == null ? null : course.getTitle(),
                lecture.getLectureOrder(),
                lecture.isAssignmentRequired(),
                lecture.isLive(),
                lecture.getLiveStart(),
                lecture.getMeetingUrl());
    }
}
