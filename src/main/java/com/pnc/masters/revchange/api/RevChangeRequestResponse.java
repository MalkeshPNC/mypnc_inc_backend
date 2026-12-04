package com.pnc.masters.revchange.api;

import java.time.LocalDateTime;
import java.util.List;

public record RevChangeRequestResponse(
        Long requestId,
        Long ncId,
        String ncNumber,
        Long qid,
        String pcbPartNumber,
        String pcbRev,
        String pcbNewRev,
        String pcbaPartNumber,
        String pcbaRev,
        String pcbaNewRev,
        String pcbDecision,
        String assyDecision,
        String pcbKeepReason,
        String assyPartChanges,
        String assyKeepReason,
        RevChangeAnswers answers,
        String description,
        boolean assignNew,
        String quoteUpdate,
        boolean quoteUpdated,
        String quoteUpdateError,
        String status,
        Long taskId,
        Long newNcId,
        String newNcNumber,
        String createdBy,
        LocalDateTime createdAt,
        LocalDateTime approvedAt,
        List<RevChangeReviewerResponse> reviewers
) {
}
