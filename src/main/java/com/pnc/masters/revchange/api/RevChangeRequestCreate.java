package com.pnc.masters.revchange.api;

public record RevChangeRequestCreate(
        Long ncId,
        Long qid,
        String pcbNewRev,
        String pcbaNewRev,
        String pcbDecision,
        String assyDecision,
        String pcbKeepReason,
        String assyPartChanges,
        String assyKeepReason,
        RevChangeAnswers answers
) {
}
