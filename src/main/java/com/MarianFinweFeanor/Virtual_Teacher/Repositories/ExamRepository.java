package com.MarianFinweFeanor.Virtual_Teacher.Repositories;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Exam;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/** SCRUM-16 */
public interface ExamRepository extends JpaRepository<Exam, Long> {

    Optional<Exam> findByCourse_CourseId(Long courseId);

    boolean existsByCourse_CourseIdAndActiveTrue(Long courseId);
}
