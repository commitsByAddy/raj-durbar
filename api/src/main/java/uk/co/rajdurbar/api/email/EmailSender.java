package uk.co.rajdurbar.api.email;

/**
 * Sends one email. Throws if the email was not accepted. Then the outbox tries again.
 * {@code html} can be null: then the email has only the plain-text body.
 */
public interface EmailSender {

    void send(String to, String subject, String body, String html);
}
