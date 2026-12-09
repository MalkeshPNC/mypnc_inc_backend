package com.pnc.masters.ncmaster.api;

import java.util.List;

public record NcMasterPageResponse(
        List<NcMasterResponse> items,
        long total,
        int page,
        int size
) {
}
