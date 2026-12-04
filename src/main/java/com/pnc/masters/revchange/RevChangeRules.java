package com.pnc.masters.revchange;

final class RevChangeRules {

    static final String ASSIGN_NEW = "Assign New NC";
    static final String KEEP_SAME = "Keep Same NC";

    private RevChangeRules() {
    }

    static String plain(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        return value.replaceAll("<[^>]*>", " ")
                .replace("&amp;", "&")
                .replaceAll("\\s+", " ")
                .trim();
    }

    static boolean assignNew(String pcbDecision, String assyDecision) {
        return startsWith(pcbDecision, ASSIGN_NEW) || startsWith(assyDecision, ASSIGN_NEW);
    }

    /** The quote rev write is eligible only when both decisions keep the same NC. */
    static boolean keepSameQuote(String pcbDecision, String assyDecision) {
        return startsWith(pcbDecision, KEEP_SAME) && startsWith(assyDecision, KEEP_SAME);
    }

    private static boolean startsWith(String decision, String prefix) {
        return plain(decision).startsWith(prefix);
    }
}
