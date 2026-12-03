package com.catfish.battery;

/**
 * Key presses for the in-app number pad on price boxes. The head unit's own number pad has no decimal point,
 * so this pad adds one. Pure logic, no Android types, so it is unit tested.
 */
final class PriceKeypad {
    /** Keeps the longest value a price can take (USD 0.649 has three decimals). */
    static final int MAX_DECIMALS = 3;
    static final int MAX_DIGITS = 9;

    private PriceKeypad() { }

    /** The box after a key: its text, where the cursor goes, and whether anything changed. */
    static final class Edit {
        final String text;
        final int cursor;
        final boolean changed;
        Edit(String text, int cursor, boolean changed) {
            this.text = text;
            this.cursor = cursor;
            this.changed = changed;
        }
    }

    /** The text after pressing {@code key} with the cursor at the end: a digit, "." or "back". */
    static String press(String current, String key) {
        String text = current == null ? "" : current;
        return press(text, text.length(), text.length(), key).text;
    }

    /**
     * Presses {@code key} with the selection {@code selStart..selEnd} (equal when it is just a cursor; any value outside
     * the text, such as -1 for "no selection", counts as the end). A key goes where the cursor is and replaces selected
     * text. Presses that do not fit are ignored and report {@code changed == false}, so the form is not marked as edited.
     */
    static Edit press(String current, int selStart, int selEnd, String key) {
        String text = current == null ? "" : current;
        int a = clamp(selStart, text.length()), b = clamp(selEnd, text.length());
        int from = Math.min(a, b), to = Math.max(a, b);
        Edit same = new Edit(text, to, false);
        if (key == null) return same;
        if ("back".equals(key)) {
            if (from == to) {
                if (from == 0) return same;
                from--;
            }
            return new Edit(text.substring(0, from) + text.substring(to), from, true);
        }
        boolean digit = key.length() == 1 && key.charAt(0) >= '0' && key.charAt(0) <= '9';
        if (!digit && !".".equals(key)) return same;
        String next = text.substring(0, from) + key + text.substring(to);
        int cursor = from + 1;
        if (next.length() > 1 && next.charAt(0) == '0' && Character.isDigit(next.charAt(1))) {
            next = next.substring(1); // a leading zero gives way to the digit typed after it
            cursor--;
        }
        return fits(next) ? new Edit(next, cursor, !next.equals(text)) : same;
    }

    private static boolean fits(String text) {
        int dot = text.indexOf('.');
        if (dot >= 0 && (text.indexOf('.', dot + 1) >= 0 || text.length() - dot - 1 > MAX_DECIMALS)) return false;
        return text.replace(".", "").length() <= MAX_DIGITS && text.length() <= MAX_DIGITS + 1;
    }

    private static int clamp(int at, int length) { return at < 0 || at > length ? length : at; }
}
