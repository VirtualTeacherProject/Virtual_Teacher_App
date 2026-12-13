package com.MarianFinweFeanor.Virtual_Teacher.Service;

import com.MarianFinweFeanor.Virtual_Teacher.Model.Course;
import com.MarianFinweFeanor.Virtual_Teacher.Model.Enrollment;
import com.MarianFinweFeanor.Virtual_Teacher.Model.User;
import com.MarianFinweFeanor.Virtual_Teacher.Repositories.EnrollmentRepository;
import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.CertificateService;
import com.MarianFinweFeanor.Virtual_Teacher.exceptions.EntityNotFoundException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

@Service
public class CertificateServiceImpl implements CertificateService {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);
    private static final double DEFAULT_PASSING_GRADE = 50.0;   // as in EnrollmentServiceImpl.ensureCanRateCourse

    private final EnrollmentRepository enrollmentRepository;

    public CertificateServiceImpl(EnrollmentRepository enrollmentRepository) {
        this.enrollmentRepository = enrollmentRepository;
    }

    @Override
    public boolean isEligible(Enrollment enrollment) {
        if (enrollment == null || enrollment.getCompletionStatus() != Enrollment.CompletionStatus.COMPLETED) {
            return false;
        }
        Double average = enrollment.getAverageGrade();
        return average == null || average >= passingGrade(enrollment.getCourse());
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] generateCertificate(String studentEmail, Long courseId) {
        Enrollment enrollment = enrollmentRepository.findByStudent_EmailAndCourse_CourseId(studentEmail, courseId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Enrollment for user", studentEmail + " & course " + courseId));
        if (!isEligible(enrollment)) {
            throw new IllegalStateException(
                    "A certificate is available only after you complete and pass the course.");
        }
        return renderCertificate(enrollment);
    }

    @Override
    public byte[] renderCertificate(Enrollment enrollment) {
        Course course = enrollment.getCourse();
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        PDType1Font italic = new PDType1Font(Standard14Fonts.FontName.HELVETICA_OBLIQUE);

        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDRectangle a4Landscape = new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth());
            PDPage page = new PDPage(a4Landscape);
            document.addPage(page);

            PDDocumentInformation info = document.getDocumentInformation();
            info.setTitle("Certificate of Completion - " + printable(course.getTitle()));
            info.setAuthor("Virtual Teacher");

            float width = a4Landscape.getWidth();
            float height = a4Landscape.getHeight();
            try (PDPageContentStream cs = new PDPageContentStream(document, page)) {
                // double border
                cs.setLineWidth(4f);
                cs.addRect(24, 24, width - 48, height - 48);
                cs.stroke();
                cs.setLineWidth(1f);
                cs.addRect(34, 34, width - 68, height - 68);
                cs.stroke();

                float y = height - 120;
                centered(cs, bold, 36, "Certificate of Completion", width, y);
                centered(cs, regular, 14, "This certifies that", width, y -= 70);
                centered(cs, bold, 28, displayName(enrollment.getStudent()), width, y -= 50);
                centered(cs, regular, 14, "has successfully completed the course", width, y -= 45);
                centered(cs, bold, 22, course.getTitle(), width, y -= 40);

                StringBuilder details = new StringBuilder();
                if (course.getTopic() != null && !course.getTopic().isBlank()) {
                    details.append("Topic: ").append(course.getTopic());
                }
                if (enrollment.getAverageGrade() != null) {
                    if (!details.isEmpty()) details.append("   |   ");
                    details.append("Final grade: ").append(formatGrade(enrollment.getAverageGrade()));
                }
                if (!details.isEmpty()) {
                    centered(cs, regular, 13, details.toString(), width, y -= 35);
                }

                LocalDateTime completedAt = enrollment.getCompletedAt() != null
                        ? enrollment.getCompletedAt() : LocalDateTime.now();
                centered(cs, regular, 13, "Completed on " + DATE.format(completedAt), width, y -= 25);

                if (course.getTeacher() != null) {
                    centered(cs, italic, 13, "Teacher: " + displayName(course.getTeacher()), width, 90);
                }
                centered(cs, regular, 9, "Virtual Teacher - certificate no. VT-"
                        + course.getCourseId() + "-" + enrollment.getEnrollmentId(), width, 55);
            }

            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not create the certificate", e);
        }
    }

    @Override
    public String fileName(Enrollment enrollment) {
        String title = enrollment.getCourse().getTitle();
        String slug = title == null ? "" : Normalizer.normalize(title, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-|-$)", "");
        return "certificate-" + (slug.isEmpty() ? "course-" + enrollment.getCourse().getCourseId() : slug) + ".pdf";
    }

    private static void centered(PDPageContentStream cs, PDFont font, float size, String text,
                                 float pageWidth, float y) throws IOException {
        String safe = printable(text, font);
        float textWidth = font.getStringWidth(safe) / 1000 * size;
        // shrink long lines so they fit inside the border
        float maxWidth = pageWidth - 120;
        if (textWidth > maxWidth) {
            size = size * maxWidth / textWidth;
            textWidth = maxWidth;
        }
        cs.beginText();
        cs.setFont(font, size);
        cs.newLineAtOffset((pageWidth - textWidth) / 2, y);
        cs.showText(safe);
        cs.endText();
    }

    private static String printable(String text) {
        return printable(text, new PDType1Font(Standard14Fonts.FontName.HELVETICA));
    }

    /**
     * The standard PDF fonts only cover WinAnsi (Latin-1 plus a few signs):
     * accents are stripped from characters outside it (ş -> s) and anything
     * still unsupported becomes '?', so a name never breaks the certificate.
     */
    static String printable(String text, PDFont font) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder();
        text.codePoints().forEach(cp -> {
            String ch = new String(Character.toChars(cp));
            if (Character.isISOControl(cp)) {
                sb.append(' ');
            } else if (canEncode(font, ch)) {
                sb.append(ch);
            } else {
                String base = Normalizer.normalize(ch, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
                sb.append(!base.isEmpty() && canEncode(font, base) ? base : "?");
            }
        });
        return sb.toString();
    }

    private static boolean canEncode(PDFont font, String s) {
        try {
            font.encode(s);
            return true;
        } catch (IOException | IllegalArgumentException e) {
            return false;
        }
    }

    private static double passingGrade(Course course) {
        return course != null && course.getPassingGrade() != null ? course.getPassingGrade() : DEFAULT_PASSING_GRADE;
    }

    private static String formatGrade(double grade) {
        return grade == Math.floor(grade) ? String.valueOf((long) grade) : String.format(Locale.ROOT, "%.2f", grade);
    }

    private static String displayName(User user) {
        if (user == null) return "";
        String name = ((user.getFirstName() == null ? "" : user.getFirstName()) + " "
                + (user.getLastName() == null ? "" : user.getLastName())).trim();
        return name.isEmpty() ? user.getEmail() : name;
    }
}
