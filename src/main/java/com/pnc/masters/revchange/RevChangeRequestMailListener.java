package com.pnc.masters.revchange;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class RevChangeRequestMailListener {

    private final RevChangeRequestMailer mailer;

    public RevChangeRequestMailListener(RevChangeRequestMailer mailer) {
        this.mailer = mailer;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onSubmitted(RevChangeRequestSubmitted event) {
        mailer.send(event.requestId());
    }
}
