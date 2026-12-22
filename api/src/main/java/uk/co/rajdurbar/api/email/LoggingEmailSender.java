package uk.co.rajdurbar.api.email;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Local development only: logs instead of sending. Never logs the address or body (hld.md 3.4). */
class LoggingEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingEmailSender.class);

    @Override
    public void send(String to, String subject, String body, String html) {
        log.info("Email not sent (local profile): \"{}\", {} characters, HTML: {}", subject, body.length(),
                html != null);
    }
}
