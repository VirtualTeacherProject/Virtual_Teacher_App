package com.MarianFinweFeanor.Virtual_Teacher.Repositories;

import com.MarianFinweFeanor.Virtual_Teacher.Model.CourseGroup;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/** SCRUM-30 */
public interface CourseGroupRepository extends JpaRepository<CourseGroup, Long> {

    List<CourseGroup> findByCourse_CourseIdOrderByNameAsc(Long courseId);

    /** A group only through its own course, so an id from another course is not found. */
    Optional<CourseGroup> findByGroupIdAndCourse_CourseId(Long groupId, Long courseId);

    List<CourseGroup> findByCourse_CourseIdAndNameIgnoreCase(Long courseId, String name);
}
