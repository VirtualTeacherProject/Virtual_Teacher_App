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
}
