package com.pnc.masters.customer.api;

import java.time.LocalDateTime;

/** Enough of a customer for a picker, a name suggestion, or a remarks notice. */
public record CustomerLookupResponse(
        Long custId,
        String customer,
        LocalDateTime custEntryDt,
        String referredBy,
        String remarks
) {
}
