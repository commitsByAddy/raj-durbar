package uk.co.rajdurbar.api.email;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class OutboxSenderTest {

    private final OutboxRepository outbox = mock(OutboxRepository.class);
    private final EmailSender sender = mock(EmailSender.class);
    private final OutboxSender job = new OutboxSender(outbox, sender);

    private static OutboxRepository.Claimed email(String to) {
        return new OutboxRepository.Claimed(UUID.randomUUID(), UUID.randomUUID(), "CONFIRMED", to, "Subject",
                "Body", "<p>Body</p>", 1, java.time.OffsetDateTime.now());
    }

    @Test
    void deletesWhatWasSentAndKeepsWhatFailedForARetry() {
        OutboxRepository.Claimed ok = email("sam@example.com");
        OutboxRepository.Claimed bad = email("bounce@example.com");
        when(outbox.claimDue(anyInt())).thenReturn(List.of(ok, bad));
        doThrow(new IllegalStateException("SES rejected bounce@example.com"))
                .when(sender).send("bounce@example.com", "Subject", "Body", "<p>Body</p>");

        job.sendDue();

        verify(outbox).sent(ok.id());
        // The HTML part goes to the sender with the plain text.
        verify(sender).send("sam@example.com", "Subject", "Body", "<p>Body</p>");
        // Only the exception's class is stored: its message quotes the address.
        verify(outbox).failed(bad.id(), "IllegalStateException");
        verify(outbox, never()).sent(bad.id());
        verify(outbox).purgeOldFailures();
    }

    @Test
    void stopsWhenNothingIsDue() {
        when(outbox.claimDue(anyInt())).thenReturn(List.of());

        job.sendDue();

        verify(sender, never()).send(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }
}
