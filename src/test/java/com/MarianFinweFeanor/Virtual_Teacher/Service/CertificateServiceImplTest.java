package com.MarianFinweFeanor.Virtual_Teacher.Service;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Course;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Enrollment;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.EnrollmentRepository;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

/** SCRUM-47: who gets a certificate and what it says. */
@ExtendWith(MockitoExtension.class)
class CertificateServiceImplTest {

    @Mock private EnrollmentRepository enrollmentRepository;

    private CertificateServiceImpl service;
    private Enrollment enrollment;
    private Course course;

    @BeforeEach
    void setUp() {
        service = new CertificateServiceImpl(enrollmentRepository);

        User teacher = new User();
        teacher.setFirstName("Tina");
        teacher.setLastName("Teacher");

        User student = new User();
        student.setEmail("anna@test.com");
        student.setFirstName("Anna");
        student.setLastName("Petrova");

        course = new Course();
        course.setCourseId(10L);
        course.setTitle("Java Basics");
        course.setTopic("Programming");
        course.setPassingGrade(60.0);
        course.setTeacher(teacher);

        enrollment = new Enrollment();
        enrollment.setEnrollmentId(7L);
        enrollment.setStudent(student);
        enrollment.setCourse(course);
        enrollment.setCompletionStatus(Enrollment.CompletionStatus.COMPLETED);
        enrollment.setAverageGrade(85.5);
        enrollment.setCompletedAt(LocalDateTime.of(2026, 12, 1, 10, 0));
    }

    private static String text(byte[] pdf) throws IOException {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertEquals(1, doc.getNumberOfPages());
            return new PDFTextStripper().getText(doc);
        }
    }

    @Test
    void isEligible_shouldBeTrue_whenCompletedAndPassed() {
        assertTrue(service.isEligible(enrollment));
    }

    @Test
    void isEligible_shouldBeTrue_whenCompletedWithoutGrade() {
        enrollment.setAverageGrade(null);   // a course without assignments
        assertTrue(service.isEligible(enrollment));
    }

    @Test
    void isEligible_shouldBeTrue_atExactlyThePassingGrade() {
        enrollment.setAverageGrade(60.0);
        assertTrue(service.isEligible(enrollment));
    }

    @Test
    void isEligible_shouldBeFalse_whenGradeBelowPassingGrade() {
        enrollment.setAverageGrade(59.9);
        assertFalse(service.isEligible(enrollment));
    }

    @Test
    void isEligible_shouldUseDefaultPassingGradeOf50_whenCourseHasNone() {
        course.setPassingGrade(null);
        enrollment.setAverageGrade(50.0);
        assertTrue(service.isEligible(enrollment));
        enrollment.setAverageGrade(49.0);
        assertFalse(service.isEligible(enrollment));
    }

    @Test
    void isEligible_shouldBeFalse_whenNotCompletedOrNoEnrollment() {
        enrollment.setCompletionStatus(Enrollment.CompletionStatus.IN_PROGRESS);
        assertFalse(service.isEligible(enrollment));
        assertFalse(service.isEligible(null));
    }

    @Test
    void generateCertificate_shouldRenderStudentCourseGradeAndDate() throws IOException {
        when(enrollmentRepository.findByStudent_EmailAndCourse_CourseId("anna@test.com", 10L))
                .thenReturn(Optional.of(enrollment));

        byte[] pdf = service.generateCertificate("anna@test.com", 10L);

        assertEquals("%PDF", new String(pdf, 0, 4));
        String text = text(pdf);
        assertTrue(text.contains("Certificate of Completion"));
        assertTrue(text.contains("Anna Petrova"));
        assertTrue(text.contains("Java Basics"));
        assertTrue(text.contains("Topic: Programming"));
        assertTrue(text.contains("Final grade: 85.50"));
        assertTrue(text.contains("Completed on 1 December 2026"));
        assertTrue(text.contains("Teacher: Tina Teacher"));
        assertTrue(text.contains("VT-10-7"));
    }

    @Test
    void generateCertificate_shouldThrow_whenNotEnrolled() {
        when(enrollmentRepository.findByStudent_EmailAndCourse_CourseId("anna@test.com", 10L))
                .thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> service.generateCertificate("anna@test.com", 10L));
    }

    @Test
    void generateCertificate_shouldThrow_whenNotPassed() {
        enrollment.setAverageGrade(20.0);
        when(enrollmentRepository.findByStudent_EmailAndCourse_CourseId("anna@test.com", 10L))
                .thenReturn(Optional.of(enrollment));

        assertThrows(IllegalStateException.class, () -> service.generateCertificate("anna@test.com", 10L));
    }

    @Test
    void renderCertificate_shouldHandleMinimalDataAndNonLatinNames() throws IOException {
        enrollment.getStudent().setFirstName("Şükrü");
        enrollment.getStudent().setLastName("Иванов");
        enrollment.setAverageGrade(null);
        enrollment.setCompletedAt(null);
        course.setTopic(null);
        course.setTeacher(null);
        course.setTitle("A very long course title ".repeat(8));

        String text = text(service.renderCertificate(enrollment));

        assertTrue(text.contains("Sükrü ??????"), text);
        assertFalse(text.contains("Final grade"));
        assertFalse(text.contains("Teacher:"));
        assertTrue(text.contains("Completed on"));
    }

    @Test
    void renderCertificate_shouldFallBackToEmail_whenStudentHasNoName() throws IOException {
        enrollment.getStudent().setFirstName(null);
        enrollment.getStudent().setLastName(" ");
        enrollment.setAverageGrade(90.0);

        String text = text(service.renderCertificate(enrollment));

        assertTrue(text.contains("anna@test.com"));
        assertTrue(text.contains("Final grade: 90"));
    }

    @Test
    void printable_shouldReplaceControlCharactersAndKeepLatin1() {
        PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        assertEquals("Café a b", CertificateServiceImpl.printable("Café a\nb", font));
        assertEquals("", CertificateServiceImpl.printable(null, font));
    }

    @Test
    void fileName_shouldBeASlugOfTheTitle() {
        course.setTitle("Java Basics: Ünit 1!");
        assertEquals("certificate-java-basics-unit-1.pdf", service.fileName(enrollment));
        course.setTitle("Курс");
        assertEquals("certificate-course-10.pdf", service.fileName(enrollment));
        course.setTitle(null);
        assertEquals("certificate-course-10.pdf", service.fileName(enrollment));
    }
}
