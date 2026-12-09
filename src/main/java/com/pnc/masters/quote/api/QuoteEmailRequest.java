package com.pnc.masters.quote.api;

/**
 * @param attachPdf null and true both attach the stored quote PDF. False sends the message with no file.
 * @param kind      {@code quote} or {@code feedback}. Null is a quote email.
 */
public record QuoteEmailRequest(String to, String cc, String subject, String body, Boolean attachPdf, String kind) {

    public boolean includePdf() {
        return attachPdf == null || attachPdf;
    }
}
