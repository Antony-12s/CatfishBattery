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

    /** The text after pressing {@code key}: a digit, "." or "back". Presses that do not fit are ignored. */
    static String press(String current, String key) {
        String text = current == null ? "" : current;
        if ("back".equals(key)) return text.isEmpty() ? text : text.substring(0, text.length() - 1);
        if (".".equals(key)) return text.contains(".") || text.length() >= MAX_DIGITS + 1 ? text : text + ".";
        if (key == null || key.length() != 1 || key.charAt(0) < '0' || key.charAt(0) > '9') return text;
        int dot = text.indexOf('.');
        if (dot >= 0) return text.length() - dot - 1 >= MAX_DECIMALS ? text : text + key;
        if (text.replace(".", "").length() >= MAX_DIGITS) return text;
        if ("0".equals(text)) return key;
        return text + key;
    }
}
