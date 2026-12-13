package com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Enrollment;

/**
 * SCRUM-47: PDF certificates for students who completed and passed a course
 * (every lecture finished and, when the course is graded, an average grade of
 * at least the course's passing grade — the same rule as rating a course).
 */
public interface CertificateService {

    String CONTENT_TYPE = "application/pdf";

    /** True when the enrollment is completed and passed. */
    boolean isEligible(Enrollment enrollment);

    /**
     * The certificate of the given student for the given course.
     *
     * @throws com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException if not enrolled
     * @throws IllegalStateException if the course is not completed and passed yet
     */
    byte[] generateCertificate(String studentEmail, Long courseId);

    /** Renders the certificate of an eligible enrollment. */
    byte[] renderCertificate(Enrollment enrollment);

    /** File name of the certificate, e.g. certificate-java-basics.pdf */
    String fileName(Enrollment enrollment);
}
