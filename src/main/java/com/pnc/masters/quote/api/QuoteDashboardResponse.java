package com.pnc.masters.quote.api;

import java.math.BigDecimal;
import java.util.List;

/**
 * Month counts and the open quotes the dashboard table shows.
 * Report amounts are zero unless the caller can read reports.
 */
public record QuoteDashboardResponse(
        int quotesThisMonth,
        int ordersThisMonth,
        int newCustomers,
        BigDecimal allWon,
        BigDecimal newWon,
        int winRatio,
        BigDecimal pcbRevenue,
        boolean includeReports,
        List<QuoteSummaryResponse> openQuotes
) {
}
