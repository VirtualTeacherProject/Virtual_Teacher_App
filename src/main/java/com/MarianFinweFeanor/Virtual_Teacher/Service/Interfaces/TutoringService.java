package com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces;

import com.MarianFinweFeanor.Virtual_Teacher.Model.TutoringSlot;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

/**
 * SCRUM-32: teacher profile pages and weekly tutoring times. The methods that take an
 * email work on that teacher's own times; the controller checks that they are approved.
 */
public interface TutoringService {

    /** @throws com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException
     *          if there is no such user or they have no profile page ({@link User#hasTeacherProfile()}) */
    User getTeacherProfile(Long teacherId);

    /** The times others may see, by weekday and start; empty while the teacher has tutoring switched off. */
    List<TutoringSlot> getPublicSlots(User teacher);

    /** All of the teacher's own times, by weekday and start, also while tutoring is switched off. */
    List<TutoringSlot> getOwnSlots(String teacherEmail);

    /** Switching off hides the times but keeps them. */
    void setTutoringEnabled(String teacherEmail, boolean enabled);

    /** @throws IllegalArgumentException if a value is missing, the end is not after the start,
     *          or the time overlaps another one on the same day */
    TutoringSlot addSlot(String teacherEmail, DayOfWeek day, LocalTime start, LocalTime end);

    /** @throws com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException if the teacher has no such time */
    void deleteSlot(String teacherEmail, Long slotId);
}
