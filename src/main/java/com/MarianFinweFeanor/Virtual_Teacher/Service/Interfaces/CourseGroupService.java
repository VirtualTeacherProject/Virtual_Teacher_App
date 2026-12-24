package com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Course;
import com.MarianFinweFeanor.Virtual_Teacher.Model.CourseGroup;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Enrollment;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;

import java.util.List;
import java.util.Map;

/**
 * SCRUM-30: groups of enrolled students. Only the course's own teacher or an admin manages
 * them (everyone else gets AccessDeniedException); a student sees their own group.
 */
public interface CourseGroupService {

    Course getManagedCourse(Long courseId, String managerEmail);

    /** The course's groups by name. */
    List<CourseGroup> getGroups(Long courseId, String managerEmail);

    /** Everyone enrolled in the course, by name, with their group (null: none). */
    List<Enrollment> getEnrollments(Long courseId, String managerEmail);

    /** @throws IllegalArgumentException if the name is blank or too long
     *  @throws com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityDuplicateException if the course has a group with that name */
    CourseGroup createGroup(Long courseId, String managerEmail, String name);

    /** Throws like {@link #createGroup}. */
    CourseGroup renameGroup(Long courseId, Long groupId, String managerEmail, String name);

    /** The members stay enrolled, without a group. */
    void deleteGroup(Long courseId, Long groupId, String managerEmail);

    /**
     * Sets the group of each given enrolment (enrolment id to group id, null: no group).
     * Enrolments that are not in the course, such as a student who has just unenrolled, are skipped.
     *
     * @return how many students changed group
     * @throws com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException if a group is not in the course; nothing is saved
     */
    int assignGroups(Long courseId, String managerEmail, Map<Long, Long> groupIdByEnrollmentId);

    /** The students in the enrolment's group by name, the student included; empty without a group. */
    List<User> getGroupMembers(Enrollment enrollment);
}
