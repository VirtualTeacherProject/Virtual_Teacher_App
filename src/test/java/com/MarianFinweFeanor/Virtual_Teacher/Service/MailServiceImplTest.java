package com.MarianFinweFeanor.Virtual_Teacher.Service;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** SCRUM-43: sending mail, or logging it when no mail server is configured. */
class MailServiceImplTest {

    @Test
    void send_shouldHandTheMessageToTheMailServer() {
        JavaMailSender sender = mock(JavaMailSender.class);
        MailServiceImpl mail = new MailServiceImpl(sender, "from@test.com");

        assertTrue(mail.send("anna@test.com", "Subject", "Body"));

        ArgumentCaptor<SimpleMailMessage> message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(message.capture());
        assertEquals("from@test.com", message.getValue().getFrom());
        assertArrayEquals(new String[]{"anna@test.com"}, message.getValue().getTo());
        assertEquals("Subject", message.getValue().getSubject());
        assertEquals("Body", message.getValue().getText());
    }

    @Test
    void send_shouldReportFalse_whenTheMailServerFails() {
        JavaMailSender sender = mock(JavaMailSender.class);
        doThrow(new MailSendException("down")).when(sender).send(any(SimpleMailMessage.class));

        assertFalse(new MailServiceImpl(sender, "from@test.com").send("anna@test.com", "S", "B"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void send_shouldOnlyLog_whenNoMailServerIsConfigured() {
        ObjectProvider<JavaMailSender> none = mock(ObjectProvider.class);
        when(none.getIfAvailable()).thenReturn(null);

        assertTrue(new MailServiceImpl(none, "from@test.com").send("anna@test.com", "S", "B"));
    }

    // --- SCRUM-47: attachments ---------------------------------------------

    @Test
    void sendWithAttachment_shouldSendAMultipartMessage() throws Exception {
        JavaMailSender sender = mock(JavaMailSender.class);
        jakarta.mail.internet.MimeMessage mime =
                new jakarta.mail.internet.MimeMessage((jakarta.mail.Session) null);
        when(sender.createMimeMessage()).thenReturn(mime);

        assertTrue(new MailServiceImpl(sender, "from@test.com").sendWithAttachment(
                "anna@test.com", "Cert", "Body", "c.pdf", new byte[]{1, 2}, "application/pdf"));

        verify(sender).send(mime);
        assertEquals("Cert", mime.getSubject());
        assertEquals("anna@test.com", mime.getAllRecipients()[0].toString());
        mime.saveChanges();
        var multipart = (jakarta.mail.internet.MimeMultipart) mime.getContent();
        boolean hasPdf = false;
        for (int i = 0; i < multipart.getCount(); i++) {
            hasPdf |= "c.pdf".equals(multipart.getBodyPart(i).getFileName());
        }
        assertTrue(hasPdf);
    }

    @Test
    void sendWithAttachment_shouldReportFalse_whenTheMailServerFails() {
        JavaMailSender sender = mock(JavaMailSender.class);
        when(sender.createMimeMessage()).thenReturn(
                new jakarta.mail.internet.MimeMessage((jakarta.mail.Session) null));
        doThrow(new MailSendException("down")).when(sender).send(any(jakarta.mail.internet.MimeMessage.class));

        assertFalse(new MailServiceImpl(sender, "from@test.com").sendWithAttachment(
                "anna@test.com", "S", "B", "c.pdf", new byte[]{1}, "application/pdf"));
    }

    @Test
    void sendWithAttachment_shouldOnlyLog_whenNoMailServerIsConfigured() {
        assertTrue(new MailServiceImpl((JavaMailSender) null, "from@test.com").sendWithAttachment(
                "anna@test.com", "S", "B", "c.pdf", new byte[]{1}, "application/pdf"));
    }
}
