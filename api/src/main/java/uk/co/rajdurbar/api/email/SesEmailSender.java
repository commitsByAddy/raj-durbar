package uk.co.rajdurbar.api.email;

import software.amazon.awssdk.services.sesv2.SesV2Client;

/** Sends through Amazon SES from {@code info@rajdurbar.co.uk}, so replies reach the M365 inbox. */
class SesEmailSender implements EmailSender {

    private final SesV2Client ses;
    private final String from;

    SesEmailSender(SesV2Client ses, String from) {
        this.ses = ses;
        this.from = from;
    }

    @Override
    public void send(String to, String subject, String body, String html) {
        // With both parts, SES sends multipart/alternative. Clients that block
        // HTML show the plain text.
        ses.sendEmail(r -> r
                .fromEmailAddress(from)
                .destination(d -> d.toAddresses(to))
                .content(c -> c.simple(m -> m
                        .subject(s -> s.data(subject).charset("UTF-8"))
                        .body(b -> {
                            b.text(t -> t.data(body).charset("UTF-8"));
                            if (html != null) {
                                b.html(h -> h.data(html).charset("UTF-8"));
                            }
                        }))));
    }
}
