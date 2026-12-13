package com.MarianFinweFeanor.Virtual_Teacher.Service;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Enrollment;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.EnrollmentRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CertificateService;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.MailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Optional;

/**
 * SCRUM-47: emails the PDF certificate when a student completes and passes a
 * course. Same pattern as EnrollmentConfirmationMailer: after commit, in the
 * background, and failures are only logged.
 */
@Component
public class CertificateMailer {

    private static final Logger log = LoggerFactory.getLogger(CertificateMailer.class);

    private final EnrollmentRepository enrollmentRepository;
    private final CertificateService certificateService;
    private final MailService mailService;
    private final String baseUrl;

    public CertificateMailer(EnrollmentRepository enrollmentRepository,
                             CertificateService certificateService,
                             MailService mailService,
                             @Value("${app.base-url:http://localhost:8080}") String baseUrl) {
        this.enrollmentRepository = enrollmentRepository;
        this.certificateService = certificateService;
        this.mailService = mailService;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void onCourseCompleted(CourseCompletedEvent event) {
        try {
            Optional<Enrollment> found = enrollmentRepository
                    .findByStudent_EmailAndCourse_CourseId(event.studentEmail(), event.courseId());
            if (found.isEmpty() || !certificateService.isEligible(found.get())) {
                log.warn("Certificate not sent: enrollment of {} in course {} is missing or not completed",
                        event.studentEmail(), event.courseId());
                return;
            }
            Enrollment enrollment = found.get();
            byte[] pdf = certificateService.renderCertificate(enrollment);
            String title = enrollment.getCourse().getTitle();
            boolean sent = mailService.sendWithAttachment(event.studentEmail(),
                    "Your certificate for " + title,
                    buildText(enrollment),
                    certificateService.fileName(enrollment), pdf, CertificateService.CONTENT_TYPE);
            if (!sent) {
                log.warn("Certificate for course {} could not be sent to {}", event.courseId(), event.studentEmail());
            }
        } catch (RuntimeException e) {
            log.warn("Certificate for course {} to {} failed: {}",
                    event.courseId(), event.studentEmail(), e.getMessage());
        }
    }

    String buildText(Enrollment enrollment) {
        Long courseId = enrollment.getCourse().getCourseId();
        return "Congratulations!\n\n"
                + "You have completed \"" + enrollment.getCourse().getTitle() + "\".\n"
                + "Your certificate is attached to this email. You can also download it at any time from\n"
                + baseUrl + "/courses/" + courseId + "/certificate\n\n"
                + "Virtual Teacher\n";
    }
}
