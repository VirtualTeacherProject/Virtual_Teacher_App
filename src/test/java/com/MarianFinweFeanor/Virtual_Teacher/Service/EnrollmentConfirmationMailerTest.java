package com.MarianFinweFeanor.Virtual_Teacher.Service;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Course;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Lecture;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.CourseRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.LectureRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.UserRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.MailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.annotation.Async;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EnrollmentConfirmationMailerTest {

    @Mock private UserRepository userRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private LectureRepository lectureRepository;
    @Mock private MailService mailService;

    private EnrollmentConfirmationMailer mailer;
    private User student;
    private Course course;

    @BeforeEach
    void setUp() {
        mailer = new EnrollmentConfirmationMailer(userRepository, courseRepository,
                lectureRepository, mailService, "http://example.test/");

        student = new User();
        student.setEmail("student@test.com");
        student.setFirstName("Ada");
        student.setLastName("Lovelace");

        User teacher = new User();
        teacher.setEmail("teacher@test.com");
        teacher.setFirstName("Alan");
        teacher.setLastName("Turing");

        course = new Course();
        course.setCourseId(10L);
        course.setTitle("Java Basics");
        course.setTopic("Java");
        course.setTeacher(teacher);
        course.setStartDate(LocalDateTime.of(2027, 1, 15, 9, 30));
        course.setPassingGrade(60.0);
        course.setLecturesInOrder(true);
        course.setAttendanceRequired(false);
    }

    private Lecture lecture(String title, boolean live, LocalDateTime start) {
        Lecture l = new Lecture();
        l.setTitle(title);
        l.setLive(live);
        l.setLiveStart(start);
        return l;
    }

    private void stubFound(List<Lecture> lectures) {
        when(userRepository.findByEmail("student@test.com")).thenReturn(Optional.of(student));
        when(courseRepository.findById(10L)).thenReturn(Optional.of(course));
        when(lectureRepository.findAllByCourse_CourseIdOrderByLectureOrderAscLectureIdAsc(10L)).thenReturn(lectures);
    }

    @Test
    void sendsEmailWithCourseInfoRulesAndLecturesInOrder() {
        stubFound(List.of(lecture("Intro", false, null),
                lecture("Live Q&A", true, LocalDateTime.of(2027, 1, 20, 18, 0))));
        when(mailService.send(anyString(), anyString(), anyString())).thenReturn(true);

        mailer.onEnrollmentCreated(new EnrollmentCreatedEvent("student@test.com", 10L));

        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(mailService).send(eq("student@test.com"), eq("You are enrolled in Java Basics"), text.capture());
        String body = text.getValue();
        assertTrue(body.contains("Hello Ada Lovelace"));
        assertTrue(body.contains("Topic: Java"));
        assertTrue(body.contains("Teacher: Alan Turing"));
        assertTrue(body.contains("Start date: 2027-01-15 09:30"));
        assertTrue(body.contains("Course page: http://example.test/courses/10"));
        assertTrue(body.contains("Passing grade: 60"));
        assertTrue(body.contains("Lectures must be completed in order: yes"));
        assertTrue(body.contains("Attendance required: no"));
        assertTrue(body.contains("Lectures (2)"));
        assertTrue(body.indexOf("1. Intro") < body.indexOf("2. Live Q&A (live, 2027-01-20 18:00)"));
        assertFalse(body.contains("meeting"), "meeting links must not be emailed");
    }

    @Test
    void handlesMissingOptionalFieldsAndNoLectures() {
        course.setTeacher(null);
        course.setTopic(null);
        course.setStartDate(null);
        course.setPassingGrade(null);
        student.setFirstName(null);
        student.setLastName(null);

        String body = mailer.buildText(student, course, List.of());

        assertTrue(body.contains("Hello student@test.com"));
        assertTrue(body.contains("Teacher: -"));
        assertTrue(body.contains("Topic: -"));
        assertTrue(body.contains("Start date: -"));
        assertTrue(body.contains("Passing grade: 50"));
        assertTrue(body.contains("Lectures: none published yet."));
    }

    @Test
    void fractionalPassingGradeIsShownAsIs() {
        course.setPassingGrade(55.5);
        assertTrue(mailer.buildText(student, course, List.of()).contains("Passing grade: 55.5"));
    }

    @Test
    void failedSendIsSwallowed() {
        stubFound(List.of());
        when(mailService.send(anyString(), anyString(), anyString())).thenReturn(false);

        assertDoesNotThrow(() -> mailer.onEnrollmentCreated(new EnrollmentCreatedEvent("student@test.com", 10L)));
        verify(mailService).send(anyString(), anyString(), anyString());
    }

    @Test
    void exceptionWhileSendingIsSwallowed() {
        stubFound(List.of());
        when(mailService.send(anyString(), anyString(), anyString())).thenThrow(new IllegalStateException("smtp down"));

        assertDoesNotThrow(() -> mailer.onEnrollmentCreated(new EnrollmentCreatedEvent("student@test.com", 10L)));
    }

    @Test
    void nothingSentWhenUserOrCourseIsGone() {
        when(userRepository.findByEmail("student@test.com")).thenReturn(Optional.of(student));
        when(courseRepository.findById(10L)).thenReturn(Optional.empty());

        mailer.onEnrollmentCreated(new EnrollmentCreatedEvent("student@test.com", 10L));

        verifyNoInteractions(mailService);
    }

    @Test
    void listenerRunsAfterCommitAndAsynchronously() throws NoSuchMethodException {
        var method = EnrollmentConfirmationMailer.class.getMethod("onEnrollmentCreated", EnrollmentCreatedEvent.class);
        assertEquals(TransactionPhase.AFTER_COMMIT, method.getAnnotation(TransactionalEventListener.class).phase());
        assertNotNull(method.getAnnotation(Async.class));
    }
}
