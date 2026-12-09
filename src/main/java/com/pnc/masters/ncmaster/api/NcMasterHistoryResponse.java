package com.pnc.masters.ncmaster.api;

import java.time.LocalDateTime;

public record NcMasterHistoryResponse(
        Long historyId,
        String fieldName,
        String oldValue,
        String newValue,
        Long changedByUserId,
        String changedByName,
        LocalDateTime changedAt
) {
}
