package com.pnc.masters.revchange.api;

import java.time.LocalDateTime;

public record RevChangeReviewerResponse(
        Long userId,
        String name,
        boolean notified,
        boolean emailed,
        String email,
        String emailError,
        String decision,
        LocalDateTime approvedAt,
        String comment,
        String taskStatus
) {
}
