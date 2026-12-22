-- The HTML part of a guest email. The plain-text part stays in body.
-- Rows from before this change have no HTML: they are sent as plain text only.
alter table email_outbox add column html_body text;
