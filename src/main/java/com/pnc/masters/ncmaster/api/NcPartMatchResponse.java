package com.pnc.masters.ncmaster.api;

public record NcPartMatchResponse(
        Long ncId,
        String ncNumber,
        String partNumber,
        String rev,
        int percent,
        boolean pendingRevChange
) {
}
