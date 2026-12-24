package com.MarianFinweFeanor.Virtual_Teacher.Repositories;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Course;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Enrollment;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {
    List<Enrollment> findByStudent(User student);
    List<Enrollment> findByCourse(Course course);

    List<Enrollment> findByCourse_CourseId(Long courseId);

    // Audit issue 18: the enrolments of a course, oldest first
    List<Enrollment> findByCourse_CourseIdOrderByEnrolledAtAsc(Long courseId);

    boolean existsByStudentAndCourse(User student, Course course);

    // For quick checks
    boolean existsByStudent_EmailAndCourse_CourseId(String email, Long courseId);

    // For unenroll
    Optional<Enrollment> findByStudent_EmailAndCourse_CourseId(String email, Long courseId);

    Optional<Enrollment> findByStudent_UserIdAndCourse_CourseId
            (Long studentUserId, Long courseId);


    List<Enrollment> findByStudent_Email(String email);

    // Handy shortcuts:
    @Query("select e.course.courseId from Enrollment e where e.student.email = :email")
    Set<Long> findCourseIdsByStudentEmail(@Param("email") String email);

    @Query("select e.course.courseId from Enrollment e where e.student.email = :email")
    Set<Long> findEnrolledCourseIdsByEmail(@Param("email") String email);

    // Reviews of a course (SCRUM-31), newest first
    List<Enrollment> findByCourse_CourseIdAndRatingIsNotNullOrderByRatedAtDesc(Long courseId);

    @Query("select avg(e.rating) from Enrollment e where e.course.courseId = :courseId and e.rating is not null")
    Double averageRatingForCourse(@Param("courseId") Long courseId);

    @Query("select e.student from Enrollment e where e.course.courseId = :courseId")
    List<User> findStudentsByCourseId(@Param("courseId") Long courseId);

    // SCRUM-51: the students expected at a live session are those enrolled when it started
    @Query("select e.student from Enrollment e where e.course.courseId = :courseId and e.enrolledAt <= :time")
    List<User> findStudentsByCourseIdEnrolledBy(@Param("courseId") Long courseId,
                                                @Param("time") LocalDateTime time);

    // SCRUM-30: student groups
    @Query("select e from Enrollment e join fetch e.student s left join fetch e.courseGroup "
            + "where e.course.courseId = :courseId order by s.firstName, s.lastName, e.enrollmentId")
    List<Enrollment> findWithGroupByCourseId(@Param("courseId") Long courseId);

    @Query("select s from Enrollment e join e.student s "
            + "where e.courseGroup.groupId = :groupId order by s.firstName, s.lastName, s.userId")
    List<User> findStudentsByGroupId(@Param("groupId") Long groupId);

    List<Enrollment> findByCourseGroup_GroupId(Long groupId);

    // A bulk update: it runs at once, so the groups can be deleted before the enrolments
    @Modifying(flushAutomatically = true)
    @Query("update Enrollment e set e.courseGroup = null where e.course.courseId = :courseId")
    void clearGroupsInCourse(@Param("courseId") Long courseId);


}
