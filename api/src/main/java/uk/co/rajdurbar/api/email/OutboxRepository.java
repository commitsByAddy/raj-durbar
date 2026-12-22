package uk.co.rajdurbar.api.email;

import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The {@code email_outbox} table. All times are the database's, so every API task agrees. */
@Repository
public class OutboxRepository {

    /** After this many failed attempts an email stops being retried. */
    static final int MAX_ATTEMPTS = 8;

    /** An email claimed for sending. {@code attempts} includes this one. */
    record Claimed(UUID id, UUID bookingId, String kind, String toAddress, String subject, String body,
            String htmlBody, int attempts, OffsetDateTime createdAt) {}

    private final JdbcClient jdbc;

    public OutboxRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Queues an email. Call inside the transaction that changes the booking. */
    public void add(UUID bookingId, String kind, String to, String subject, String body, String html) {
        jdbc.sql("""
                insert into email_outbox (booking_id, kind, to_address, subject, body, html_body)
                values (:booking, :kind, :to, :subject, :body, :html)""")
                .param("booking", bookingId)
                .param("kind", kind)
                .param("to", to)
                .param("subject", subject)
                .param("body", body)
                .param("html", html)
                .update();
    }

    /**
     * Claims up to {@code limit} due emails for two minutes, oldest first, so a
     * guest gets "confirmed" before "changed". {@code skip locked} and the lease
     * mean two API tasks never claim the same email.
     */
    List<Claimed> claimDue(int limit) {
        return jdbc.sql("""
                update email_outbox
                   set locked_until = now() + interval '2 minutes', attempts = attempts + 1
                 where id in (select id from email_outbox
                               where failed_at is null and send_after <= now()
                                 and (locked_until is null or locked_until < now())
                               order by created_at
                               limit :limit
                                 for update skip locked)
                returning id, booking_id, kind, to_address, subject, body, html_body, attempts, created_at""")
                .param("limit", limit)
                .query(Claimed.class)
                .list()
                .stream()
                // update … returning gives rows in no particular order.
                .sorted(Comparator.comparing(Claimed::createdAt))
                .toList();
    }

    void sent(UUID id) {
        jdbc.sql("delete from email_outbox where id = :id").param("id", id).update();
    }

    /**
     * Tries again after 2, 4, 8 … minutes (at most an hour); gives up after
     * {@link #MAX_ATTEMPTS}. {@code error} must not contain guest details.
     */
    void failed(UUID id, String error) {
        jdbc.sql("""
                update email_outbox
                   set send_after = now() + make_interval(mins => least(power(2, attempts)::int, 60)),
                       locked_until = null,
                       last_error = :error,
                       failed_at = case when attempts >= :max then now() end
                 where id = :id""")
                .param("id", id)
                .param("error", error)
                .param("max", MAX_ATTEMPTS)
                .update();
    }

    /** Emails that gave up more than 30 days ago hold guest details we no longer need. */
    int purgeOldFailures() {
        return jdbc.sql("delete from email_outbox where failed_at < now() - interval '30 days'").update();
    }
}
