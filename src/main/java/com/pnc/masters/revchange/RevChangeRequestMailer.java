package com.pnc.masters.revchange;

import com.pnc.masters.quote.mail.CompanyMailbox;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RevChangeRequestMailer {

    private final RevChangeRequestRepository requests;
    private final RevChangeApprovalRepository approvals;
    private final CompanyMailbox mail;

    public RevChangeRequestMailer(RevChangeRequestRepository requests,
                                  RevChangeApprovalRepository approvals,
                                  CompanyMailbox mail) {
        this.requests = requests;
        this.approvals = approvals;
        this.mail = mail;
    }

    @Async
    @Transactional
    public void send(Long requestId) {
        RevChangeRequest row = requests.findById(requestId).orElse(null);
        if (row == null) {
            return;
        }
        String title = title(row.getNcNumber(), row.getQid());
        String description = row.getDescription() == null ? "" : row.getDescription();
        for (RevChangeApproval approval : approvals.findByRequestId(requestId)) {
            if (approval.isEmailed()) {
                continue;
            }
            String email = approval.getEmail();
            if (email == null || email.isBlank()) {
                continue;
            }
            try {
                mail.sendPlain(email, title, description);
                approval.setEmailed(true);
                approval.setEmailError(null);
            } catch (RuntimeException exception) {
                approval.setEmailed(false);
                approval.setEmailError(limit(exception.getMessage(), 500));
            }
            approvals.save(approval);
        }
    }

    private static String title(String ncNumber, Long qid) {
        String title = "NC Rev Change Request - " + ncNumber;
        if (qid != null) {
            title = title + " - (QID " + qid + ")";
        }
        return title;
    }

    private static String limit(String value, int max) {
        if (value == null || value.isBlank()) {
            return "The email could not be sent.";
        }
        String trimmed = value.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }
}
