package com.MarianFinweFeanor.Virtual_Teacher.Service;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Course;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Enrollment;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.EnrollmentRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CertificateService;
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

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** SCRUM-47: emailing the certificate after a course is completed and passed. */
@ExtendWith(MockitoExtension.class)
class CertificateMailerTest {

    @Mock private EnrollmentRepository enrollmentRepository;
    @Mock private CertificateService certificateService;
    @Mock private MailService mailService;

    private CertificateMailer mailer;
    private Enrollment enrollment;
    private final CourseCompletedEvent event = new CourseCompletedEvent("anna@test.com", 10L);

    @BeforeEach
    void setUp() {
        mailer = new CertificateMailer(enrollmentRepository, certificateService, mailService, "http://vt.test/");
        Course course = new Course();
        course.setCourseId(10L);
        course.setTitle("Java Basics");
        enrollment = new Enrollment();
        enrollment.setCourse(course);
    }

    @Test
    void onCourseCompleted_shouldEmailThePdf() {
        byte[] pdf = {1, 2, 3};
        when(enrollmentRepository.findByStudent_EmailAndCourse_CourseId("anna@test.com", 10L))
                .thenReturn(Optional.of(enrollment));
        when(certificateService.isEligible(enrollment)).thenReturn(true);
        when(certificateService.renderCertificate(enrollment)).thenReturn(pdf);
        when(certificateService.fileName(enrollment)).thenReturn("certificate-java-basics.pdf");
        when(mailService.sendWithAttachment(any(), any(), any(), any(), any(), any())).thenReturn(true);

        mailer.onCourseCompleted(event);

        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(mailService).sendWithAttachment(eq("anna@test.com"), eq("Your certificate for Java Basics"),
                text.capture(), eq("certificate-java-basics.pdf"), same(pdf), eq("application/pdf"));
        assertTrue(text.getValue().contains("\"Java Basics\""));
        assertTrue(text.getValue().contains("http://vt.test/courses/10/certificate"));
    }

    @Test
    void onCourseCompleted_shouldOnlyLog_whenSendingFails() {
        when(enrollmentRepository.findByStudent_EmailAndCourse_CourseId("anna@test.com", 10L))
                .thenReturn(Optional.of(enrollment));
        when(certificateService.isEligible(enrollment)).thenReturn(true);
        when(certificateService.renderCertificate(enrollment)).thenReturn(new byte[0]);
        when(mailService.sendWithAttachment(any(), any(), any(), any(), any(), any())).thenReturn(false);

        assertDoesNotThrow(() -> mailer.onCourseCompleted(event));
    }

    @Test
    void onCourseCompleted_shouldSendNothing_whenEnrollmentIsGone() {
        when(enrollmentRepository.findByStudent_EmailAndCourse_CourseId("anna@test.com", 10L))
                .thenReturn(Optional.empty());

        mailer.onCourseCompleted(event);

        verifyNoInteractions(mailService);
    }

    @Test
    void onCourseCompleted_shouldSendNothing_whenNoLongerEligible() {
        when(enrollmentRepository.findByStudent_EmailAndCourse_CourseId("anna@test.com", 10L))
                .thenReturn(Optional.of(enrollment));
        when(certificateService.isEligible(enrollment)).thenReturn(false);

        mailer.onCourseCompleted(event);

        verifyNoInteractions(mailService);
    }

    @Test
    void onCourseCompleted_shouldSwallowErrors() {
        when(enrollmentRepository.findByStudent_EmailAndCourse_CourseId(any(), any()))
                .thenThrow(new IllegalStateException("db down"));

        assertDoesNotThrow(() -> mailer.onCourseCompleted(event));
        verifyNoInteractions(mailService);
    }

    @Test
    void onCourseCompleted_shouldRunAfterCommitInTheBackground() throws NoSuchMethodException {
        var method = CertificateMailer.class.getMethod("onCourseCompleted", CourseCompletedEvent.class);
        assertNotNull(method.getAnnotation(Async.class));
        assertEquals(TransactionPhase.AFTER_COMMIT,
                method.getAnnotation(TransactionalEventListener.class).phase());
    }
}
