package com.MarianFinweFeanor.Virtual_Teacher;

import com.MarianFinweFeanor.Virtual_Teacher.Model.AttendanceStatus;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Course;
import com.MarianFinweFeanor.Virtual_Teacher.Model.CoursePrerequisite;
import com.MarianFinweFeanor.Virtual_Teacher.Model.CourseResource;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Enrollment;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Lecture;
import com.MarianFinweFeanor.Virtual_Teacher.Model.LectureProgress;
import com.MarianFinweFeanor.Virtual_Teacher.Model.LectureAttendance;
import com.MarianFinweFeanor.Virtual_Teacher.Model.LectureComment;
import com.MarianFinweFeanor.Virtual_Teacher.Model.LectureNote;
import com.MarianFinweFeanor.Virtual_Teacher.Model.ResourceRequest;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Model.UserRole;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * SCRUM-50: the same migrations on a real PostgreSQL, with the "prod" profile
 * (PostgreSQL dialect, ddl-auto=validate). The context only starts if V1 runs on
 * PostgreSQL and Hibernate accepts the resulting schema for every entity.
 */
@DataJpaTest
@ActiveProfiles({"prod", "test"})   // "test" only switches off the admin seeder
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class PostgresMigrationTest {

    private static final EmbeddedPostgres POSTGRES = startPostgres();

    private static EmbeddedPostgres startPostgres() {
        try {
            return EmbeddedPostgres.builder().start();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> POSTGRES.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
    }

    @AfterAll
    static void stopPostgres() throws IOException {
        POSTGRES.close();
    }

    @Autowired private Flyway flyway;
    @Autowired private TestEntityManager em;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void migrationsShouldRunOnPostgres() {
        assertThat(jdbc.queryForObject("select version()", String.class)).startsWith("PostgreSQL");
        assertThat(flyway.info().pending()).isEmpty();
        assertThat(flyway.info().applied()).isNotEmpty();
    }

    @Test
    void everyEntityShouldBeStorableInTheMigratedSchema() {
        User teacher = new User();
        teacher.setEmail("teacher@test.com");
        teacher.setPassword("secret");
        teacher.setFirstName("First");
        teacher.setLastName("Last");
        teacher.setRole(UserRole.TEACHER);
        teacher.setStatus("ACTIVE");
        em.persist(teacher);

        Course course = new Course();
        course.setTitle("Java");
        course.setTopic("Programming");
        course.setStatus("PUBLISHED");
        course.setTeacher(teacher);
        course.setAttendanceRequired(true);   // SCRUM-45 column (V5)
        em.persist(course);

        Lecture lecture = new Lecture();
        lecture.setTitle("Intro");
        lecture.setDescription("Description");
        lecture.setVideoUrl("https://example.com/video");
        lecture.setAssignmentFilePath("task.txt");
        lecture.setCourse(course);
        em.persist(lecture);

        Enrollment enrollment = new Enrollment();
        enrollment.setStudent(teacher);
        enrollment.setCourse(course);
        enrollment.setAverageGrade(75.5);
        em.persist(enrollment);

        com.MarianFinweFeanor.Virtual_Teacher.Model.Assignment submission =
                new com.MarianFinweFeanor.Virtual_Teacher.Model.Assignment();
        submission.setStudent(teacher);
        submission.setLecture(lecture);
        submission.setSubmissionFilePath("uploads/a.txt");
        submission.setSubmittedAt(LocalDateTime.now());
        submission.setGrade(80.0);
        em.persist(submission);

        LectureComment comment = new LectureComment();
        comment.setAuthor(teacher);
        comment.setLecture(lecture);
        comment.setComment("A comment");
        comment.setCreatedAt(LocalDateTime.now());
        em.persist(comment);   // id comes from lecture_comments_seq

        LectureNote note = new LectureNote();
        note.setUser(teacher);
        note.setLecture(lecture);
        note.setContent("A note");
        note.setUpdatedAt(LocalDateTime.now());
        em.persist(note);

        CourseResource resource = new CourseResource();
        resource.setCourse(course);
        resource.setTitle("Slides");
        resource.setUrl("https://example.com/slides");
        resource.setCreatedAt(LocalDateTime.now());
        em.persist(resource);

        ResourceRequest request = new ResourceRequest();
        request.setCourse(course);
        request.setStudent(teacher);
        request.setMessage("Please share more exercises. ".repeat(4));
        request.setCreatedAt(LocalDateTime.now());
        // SCRUM-36 columns (V4)
        request.setAssignee(teacher);
        request.setStatus(ResourceRequest.STATUS_IN_PROGRESS);
        request.setResponse("See the docs.");
        request.setRespondedAt(LocalDateTime.now());
        em.persist(request);

        // SCRUM-51 (V7): live session columns on lectures
        lecture.setLive(true);
        lecture.setLiveStart(LocalDateTime.of(2026, 12, 1, 9, 30));
        lecture.setMeetingUrl("https://meet.example.com/abc");
        em.merge(lecture);

        // SCRUM-51 (V8): order, assignment flag, in-order courses, progress
        lecture.setLectureOrder(1);
        lecture.setAssignmentRequired(true);
        course.setLecturesInOrder(true);
        em.merge(course);
        LectureProgress progress = new LectureProgress();
        progress.setLecture(lecture);
        progress.setStudent(teacher);
        progress.setFinishedAt(LocalDateTime.now());
        em.persist(progress);

        LectureAttendance attendance = new LectureAttendance();   // SCRUM-28 (V6)
        attendance.setLecture(lecture);
        attendance.setStudent(teacher);
        attendance.setStatus(AttendanceStatus.ABSENT);
        attendance.setRecordedAt(LocalDateTime.now());
        em.persist(attendance);

        Course basics = new Course();   // SCRUM-48 (V9)
        basics.setTitle("Java basics");
        basics.setTopic("Programming");
        basics.setStatus("PUBLISHED");
        basics.setTeacher(teacher);
        em.persist(basics);
        CoursePrerequisite prerequisite = new CoursePrerequisite();
        prerequisite.setCourse(course);
        prerequisite.setPrerequisiteCourse(basics);
        prerequisite.setRequired(true);
        em.persist(prerequisite);

        com.MarianFinweFeanor.Virtual_Teacher.Model.UserToken token =
                new com.MarianFinweFeanor.Virtual_Teacher.Model.UserToken();   // SCRUM-43 (V10)
        token.setToken("abc");
        token.setUser(teacher);
        token.setPurpose(com.MarianFinweFeanor.Virtual_Teacher.Model.TokenPurpose.EMAIL_VERIFICATION);
        token.setCreatedAt(LocalDateTime.of(2026, 12, 8, 12, 0));
        token.setExpiresAt(LocalDateTime.of(2026, 12, 9, 12, 0));
        em.persist(token);
        teacher.setEmailVerified(true);
        em.merge(teacher);

        // SCRUM-16 (V14)
        com.MarianFinweFeanor.Virtual_Teacher.Model.Exam exam = new com.MarianFinweFeanor.Virtual_Teacher.Model.Exam();
        exam.setCourse(course);
        exam.setOpensAt(LocalDateTime.of(2027, 1, 10, 9, 0));   // SCRUM-17 (V16)
        exam.setClosesAt(LocalDateTime.of(2027, 1, 11, 9, 0));
        com.MarianFinweFeanor.Virtual_Teacher.Model.MultipleChoiceQuestion question = new com.MarianFinweFeanor.Virtual_Teacher.Model.MultipleChoiceQuestion();
        question.setExam(exam);
        question.setText("1 + 1?");
        question.addOption("2", true);
        exam.getQuestions().add(question);
        em.persist(exam);
        com.MarianFinweFeanor.Virtual_Teacher.Model.ExamAttempt attempt = new com.MarianFinweFeanor.Virtual_Teacher.Model.ExamAttempt();
        attempt.setExam(exam);
        attempt.setStudent(teacher);
        attempt.setSubmittedAt(LocalDateTime.now());
        com.MarianFinweFeanor.Virtual_Teacher.Model.ExamAnswer answer = new com.MarianFinweFeanor.Virtual_Teacher.Model.ExamAnswer();
        answer.setAttempt(attempt);
        answer.setQuestion(question);
        answer.getSelectedOptions().add(question.getOptions().get(0));
        attempt.getAnswers().add(answer);
        // SCRUM-18 (V15): an open answer that waits for grading, so no points and no score
        com.MarianFinweFeanor.Virtual_Teacher.Model.OpenQuestion openQuestion = new com.MarianFinweFeanor.Virtual_Teacher.Model.OpenQuestion();
        openQuestion.setExam(exam);
        openQuestion.setText("Why?");
        em.persist(openQuestion);
        com.MarianFinweFeanor.Virtual_Teacher.Model.ExamAnswer openAnswer = new com.MarianFinweFeanor.Virtual_Teacher.Model.ExamAnswer();
        openAnswer.setAttempt(attempt);
        openAnswer.setQuestion(openQuestion);
        openAnswer.setText("Because.");
        attempt.getAnswers().add(openAnswer);
        em.persist(attempt);

        com.MarianFinweFeanor.Virtual_Teacher.Model.Referral referral =
                new com.MarianFinweFeanor.Virtual_Teacher.Model.Referral();   // SCRUM-44 (V13)
        referral.setInviter(teacher);
        referral.setInvitedEmail("friend@test.com");
        referral.setToken("ref");
        referral.setMessage("Join me!");
        referral.setCreatedAt(LocalDateTime.of(2026, 12, 14, 12, 0));
        referral.setExpiresAt(LocalDateTime.of(2026, 12, 21, 12, 0));
        referral.setJoinedAt(LocalDateTime.of(2026, 12, 15, 9, 0));
        referral.setJoinedUser(teacher);
        em.persist(referral);

        // SCRUM-30 (V17)
        com.MarianFinweFeanor.Virtual_Teacher.Model.CourseGroup group = new com.MarianFinweFeanor.Virtual_Teacher.Model.CourseGroup();
        group.setCourse(course);
        group.setName("Group A");
        em.persist(group);
        enrollment.setCourseGroup(group);
        enrollment.setAssistant(true);   // SCRUM-37 (V20)

        // SCRUM-32 (V19)
        teacher.setTutoringEnabled(true);
        com.MarianFinweFeanor.Virtual_Teacher.Model.TutoringSlot slot = new com.MarianFinweFeanor.Virtual_Teacher.Model.TutoringSlot();
        slot.setTeacher(teacher);
        slot.setDayOfWeek(java.time.DayOfWeek.WEDNESDAY);
        slot.setStartTime(java.time.LocalTime.of(9, 30));
        slot.setEndTime(java.time.LocalTime.of(23, 59));
        em.persist(slot);

        em.flush();
        em.clear();

        assertThat(em.find(Enrollment.class, enrollment.getEnrollmentId()).getCourseGroup().getName())
                .isEqualTo("Group A");
        assertThat(em.find(Enrollment.class, enrollment.getEnrollmentId()).isAssistant()).isTrue();
        com.MarianFinweFeanor.Virtual_Teacher.Model.TutoringSlot storedSlot = em.find(com.MarianFinweFeanor.Virtual_Teacher.Model.TutoringSlot.class, slot.getSlotId());
        assertThat(storedSlot.getStartTime()).isEqualTo(java.time.LocalTime.of(9, 30));
        assertThat(storedSlot.getEndTime()).isEqualTo(java.time.LocalTime.of(23, 59));
        assertThat(storedSlot.getTeacher().isTutoringEnabled()).isTrue();
        assertThat(em.find(LectureComment.class, comment.getCommentId()).getComment())
                .isEqualTo("A comment");
        assertThat(em.find(LectureNote.class, note.getNoteId()).getContent()).isEqualTo("A note");
        ResourceRequest storedRequest = em.find(ResourceRequest.class, request.getRequestId());
        assertThat(storedRequest.getStatus()).isEqualTo(ResourceRequest.STATUS_IN_PROGRESS);
        assertThat(storedRequest.getAssignee().getUserId()).isEqualTo(teacher.getUserId());
        assertThat(storedRequest.getResponse()).isEqualTo("See the docs.");
        assertThat(em.find(Enrollment.class, enrollment.getEnrollmentId()).getAverageGrade())
                .isEqualTo(75.5);
        assertThat(em.find(Course.class, course.getCourseId()).isAttendanceRequired()).isTrue();
        assertThat(em.find(LectureAttendance.class, attendance.getAttendanceId()).getStatus())
                .isEqualTo(AttendanceStatus.ABSENT);
        Lecture storedLecture = em.find(Lecture.class, lecture.getLectureId());
        assertThat(storedLecture.isLive()).isTrue();
        assertThat(storedLecture.getLiveStart()).isEqualTo(LocalDateTime.of(2026, 12, 1, 9, 30));
        assertThat(storedLecture.getMeetingUrl()).isEqualTo("https://meet.example.com/abc");
        assertThat(storedLecture.isAssignmentRequired()).isTrue();
        assertThat(em.find(Course.class, course.getCourseId()).isLecturesInOrder()).isTrue();
        assertThat(em.find(LectureProgress.class, progress.getProgressId()).getStudent().getUserId())
                .isEqualTo(teacher.getUserId());
        CoursePrerequisite storedPrerequisite =
                em.find(CoursePrerequisite.class, prerequisite.getPrerequisiteId());
        assertThat(storedPrerequisite.isRequired()).isTrue();
        assertThat(storedPrerequisite.getPrerequisiteCourse().getTitle()).isEqualTo("Java basics");
        com.MarianFinweFeanor.Virtual_Teacher.Model.UserToken storedToken =
                em.find(com.MarianFinweFeanor.Virtual_Teacher.Model.UserToken.class, token.getTokenId());
        assertThat(storedToken.getToken()).isEqualTo("abc");
        assertThat(storedToken.getUsedAt()).isNull();
        assertThat(em.find(User.class, teacher.getUserId()).isEmailVerified()).isTrue();
        com.MarianFinweFeanor.Virtual_Teacher.Model.Referral storedReferral =
                em.find(com.MarianFinweFeanor.Virtual_Teacher.Model.Referral.class, referral.getReferralId());
        assertThat(storedReferral.getMessage()).isEqualTo("Join me!");
        assertThat(storedReferral.getJoinedUser().getUserId()).isEqualTo(teacher.getUserId());
        assertThat(storedReferral.isJoined()).isTrue();
    }
}
