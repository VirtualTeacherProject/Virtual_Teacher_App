package com.MarianFinweFeanor.Virtual_Teacher.Repositories;

import com.MarianFinweFeanor.Virtual_Teacher.Model.ExamAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** SCRUM-16 */
public interface ExamAttemptRepository extends JpaRepository<ExamAttempt, Long> {

    List<ExamAttempt> findByExam_Course_CourseIdAndStudent_EmailOrderBySubmittedAtDesc(Long courseId, String email);

    boolean existsByExam_Course_CourseIdAndStudent_EmailAndPassedTrue(Long courseId, String email);

    boolean existsByExam_Course_CourseId(Long courseId);

    // SCRUM-18: no score yet means that a teacher still has to grade it
    boolean existsByExam_Course_CourseIdAndStudent_EmailAndScoreIsNull(Long courseId, String email);

    List<ExamAttempt> findByExam_Course_CourseIdAndScoreIsNullOrderBySubmittedAtAsc(Long courseId);

    long countByExam_Course_CourseIdAndScoreIsNull(Long courseId);

    // SCRUM-15: attempts go with a deleted course or student
    List<ExamAttempt> findByExam_Course_CourseId(Long courseId);

    List<ExamAttempt> findByStudent_UserId(Long userId);
}
