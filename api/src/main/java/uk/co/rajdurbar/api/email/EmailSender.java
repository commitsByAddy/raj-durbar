package uk.co.rajdurbar.api.email;

/** Sends one plain-text email. Throws if it wasn't accepted; the outbox retries. */
public interface EmailSender {

    void send(String to, String subject, String body);
}
