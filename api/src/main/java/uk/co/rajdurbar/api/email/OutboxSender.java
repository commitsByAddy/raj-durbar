package uk.co.rajdurbar.api.email;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Sends queued guest emails every {@code app.email.poll-interval}. Logs only
 * the kind and booking id, never the address or text (hld.md 3.4).
 */
@Component
public class OutboxSender {

    private static final Logger log = LoggerFactory.getLogger(OutboxSender.class);
    private static final int BATCH = 20;

    private final OutboxRepository outbox;
    private final EmailSender sender;

    public OutboxSender(OutboxRepository outbox, EmailSender sender) {
        this.outbox = outbox;
        this.sender = sender;
    }

    /** Sends everything due, a batch at a time. */
    @Scheduled(fixedDelayString = "${app.email.poll-interval:30s}",
            initialDelayString = "${app.email.poll-interval:30s}")
    public void sendDue() {
        List<OutboxRepository.Claimed> batch = outbox.claimDue(BATCH);
        while (!batch.isEmpty()) {
            for (OutboxRepository.Claimed email : batch) {
                send(email);
            }
            batch = batch.size() < BATCH ? List.of() : outbox.claimDue(BATCH);
        }
        int purged = outbox.purgeOldFailures();
        if (purged > 0) {
            log.info("Deleted {} emails that failed over 30 days ago", purged);
        }
    }

    private void send(OutboxRepository.Claimed email) {
        try {
            sender.send(email.toAddress(), email.subject(), email.body(), email.htmlBody());
            outbox.sent(email.id());
            log.info("Sent {} email for booking {}", email.kind(), email.bookingId());
        } catch (RuntimeException e) {
            // The class name only: SDK messages can quote the address.
            String error = e.getClass().getSimpleName();
            outbox.failed(email.id(), error);
            if (email.attempts() >= OutboxRepository.MAX_ATTEMPTS) {
                log.error("Gave up on {} email for booking {} after {} attempts: {}", email.kind(),
                        email.bookingId(), email.attempts(), error);
            } else {
                log.warn("Couldn't send {} email for booking {} (attempt {}): {}", email.kind(),
                        email.bookingId(), email.attempts(), error);
            }
        }
    }
}
