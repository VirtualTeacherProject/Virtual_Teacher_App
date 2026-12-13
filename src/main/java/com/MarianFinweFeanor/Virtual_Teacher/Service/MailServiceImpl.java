package com.MarianFinweFeanor.Virtual_Teacher.Service;

import com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces.MailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.stereotype.Service;

@Service
public class MailServiceImpl implements MailService {

    private static final Logger log = LoggerFactory.getLogger(MailServiceImpl.class);

    private final JavaMailSender mailSender;   // null when spring.mail.host is not set
    private final String from;

    @Autowired
    public MailServiceImpl(ObjectProvider<JavaMailSender> mailSender,
                           @Value("${app.mail.from:no-reply@virtual-teacher.local}") String from) {
        this(mailSender.getIfAvailable(), from);
    }

    MailServiceImpl(JavaMailSender mailSender, String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    @Override
    public boolean send(String to, String subject, String text) {
        if (mailSender == null) {
            log.info("No mail server configured (spring.mail.host); email not sent.\nTo: {}\nSubject: {}\n\n{}",
                    to, subject, text);
            return true;
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        try {
            mailSender.send(message);
            return true;
        } catch (MailException e) {
            log.warn("Could not send email '{}' to {}: {}", subject, to, e.getMessage());
            return false;
        }
    }

    @Override
    public boolean sendWithAttachment(String to, String subject, String text,
                                      String attachmentName, byte[] attachment, String contentType) {
        if (mailSender == null) {
            log.info("No mail server configured (spring.mail.host); email not sent.\nTo: {}\nSubject: {}\nAttachment: {} ({} bytes)\n\n{}",
                    to, subject, attachmentName, attachment.length, text);
            return true;
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(from);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(text);
            helper.addAttachment(attachmentName, new ByteArrayResource(attachment), contentType);
            mailSender.send(message);
            return true;
        } catch (MessagingException | MailException e) {
            log.warn("Could not send email '{}' to {}: {}", subject, to, e.getMessage());
            return false;
        }
    }
}
