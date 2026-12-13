package com.MarianFinweFeanor.Virtual_Teacher.Service.Interfaces;

/**
 * SCRUM-43: sends plain-text emails. Without an SMTP server configured
 * (spring.mail.host unset, the local default) the message is written to the
 * log instead, so links can be copied from there during development.
 */
public interface MailService {

    /** @return true if the message was handed to the mail server or logged, false if sending failed */
    boolean send(String to, String subject, String text);

    /**
     * SCRUM-47: sends a plain-text email with one attachment. Without an SMTP
     * server only the text and the attachment's name and size are logged.
     */
    boolean sendWithAttachment(String to, String subject, String text,
                               String attachmentName, byte[] attachment, String contentType);
}
