ALTER TABLE tblquote_email_outbox
    ADD COLUMN email_kind VARCHAR(16) NOT NULL DEFAULT 'quote';

ALTER TABLE tblquotes
    ADD COLUMN feedback_at DATETIME NULL;
