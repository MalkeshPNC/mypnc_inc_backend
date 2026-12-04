package com.pnc.masters.ncmaster;

/**
 * How close two part numbers are, as a percent. Separators are ignored so
 * {@code PCB-1234} and {@code pcb 1234} compare as the same code.
 */
public final class PartNumberSimilarity {

    public static final int MIN_QUERY_LENGTH = 3;
    public static final int MIN_PERCENT = 75;

    private PartNumberSimilarity() {
    }

    public static String compact(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        StringBuilder compact = new StringBuilder(value.length());
        for (int index = 0; index < value.length(); index++) {
            char character = Character.toUpperCase(value.charAt(index));
            if (character == ' ' || character == '-' || character == '_' || character == '/' || character == '.') {
                continue;
            }
            compact.append(character);
        }
        return compact.toString();
    }

    /** 100 when the compacted strings are equal. 0 when either side is blank. */
    public static int percent(String left, String right) {
        String a = compact(left);
        String b = compact(right);
        if (a.isEmpty() || b.isEmpty()) {
            return 0;
        }
        if (a.equals(b)) {
            return 100;
        }
        int distance = levenshtein(a, b);
        int longest = Math.max(a.length(), b.length());
        return (int) Math.round((1.0 - ((double) distance / longest)) * 100.0);
    }

    private static int levenshtein(String left, String right) {
        int[] previous = new int[right.length() + 1];
        int[] current = new int[right.length() + 1];
        for (int column = 0; column <= right.length(); column++) {
            previous[column] = column;
        }
        for (int row = 1; row <= left.length(); row++) {
            current[0] = row;
            char leftChar = left.charAt(row - 1);
            for (int column = 1; column <= right.length(); column++) {
                int cost = leftChar == right.charAt(column - 1) ? 0 : 1;
                current[column] = Math.min(
                        Math.min(current[column - 1] + 1, previous[column] + 1),
                        previous[column - 1] + cost);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[right.length()];
    }
}
