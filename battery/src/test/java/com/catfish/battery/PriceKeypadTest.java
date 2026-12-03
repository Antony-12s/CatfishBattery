package com.catfish.battery;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class PriceKeypadTest {
    private static String keys(String start, String... keys) {
        String text = start;
        for (String key : keys) text = PriceKeypad.press(text, key);
        return text;
    }

    @Test public void digitsBuildAPrice() {
        assertEquals("5", keys("", "5"));
        assertEquals("64", keys("", "6", "4"));
    }

    @Test public void dotAddsOneDecimalPoint() {
        assertEquals("0.649", keys("", "0", ".", "6", "4", "9"));
        assertEquals("5.", keys("5", "."));
        assertEquals("5.5", keys("5", ".", "5", "."));
    }

    @Test public void leadingZeroIsReplacedByTheDigit() {
        assertEquals("5", keys("0", "5"));
    }

    @Test public void decimalsAreCapped() {
        assertEquals("0.649", keys("0.649", "1"));
    }

    @Test public void digitsAreCapped() {
        assertEquals("123456789", keys("123456789", "0"));
    }

    @Test public void backDeletesOneCharacter() {
        assertEquals("0.6", keys("0.64", "back"));
        assertEquals("0.", keys("0.64", "back", "back"));
        assertEquals("", keys("5", "back", "back"));
    }

    @Test public void unknownKeysAreIgnored() {
        assertEquals("5", keys("5", "x", "*", ""));
        assertEquals("", PriceKeypad.press(null, "back"));
    }

    private static String at(String text, int start, int end, String key) {
        PriceKeypad.Edit edit = PriceKeypad.press(text, start, end, key);
        return edit.text.substring(0, edit.cursor) + "|" + edit.text.substring(edit.cursor);
    }

    @Test public void aKeyGoesWhereTheCursorIs() {
        assertEquals("127|.5", at("12.5", 2, 2, "7"));
        assertEquals("1.|25", at("125", 1, 1, "."));
        assertEquals("7|5", at("5", 0, 0, "7"));
    }

    @Test public void aSelectionIsReplacedByTheKey() {
        assertEquals("7|", at("12.5", 0, 4, "7"));
        assertEquals("1|5", at("12.5", 1, 3, "back"));
        assertEquals("1.7|", at("1.25", 2, 4, "7"));
    }

    @Test public void backDeletesBeforeTheCursorOrTheSelection() {
        assertEquals("1|.5", at("12.5", 2, 2, "back"));
        assertEquals("|12.5", at("12.5", 0, 0, "back"));
        assertEquals("|", at("12.5", 0, 4, "back"));
        assertEquals("1|5", at("1.25", 1, 3, "back"));
    }

    @Test public void aPressThatDoesNotFitChangesNothing() {
        assertEquals(false, PriceKeypad.press("5.5", 3, 3, ".").changed);
        assertEquals(false, PriceKeypad.press("0.649", 5, 5, "1").changed);
        assertEquals(false, PriceKeypad.press("", 0, 0, "back").changed);
        assertEquals(false, PriceKeypad.press("12", 0, 0, "x").changed);
        assertEquals("12.5", PriceKeypad.press("12.5", 1, 1, ".").text);
        assertEquals(true, PriceKeypad.press("5", 1, 1, "7").changed);
    }

    @Test public void noSelectionInfoMeansTheEnd() {
        assertEquals("125|", at("12", -1, -1, "5"));
    }

    @Test public void typingZeroInFrontOfADigitDropsTheZero() {
        assertEquals("5|", at("0", 1, 1, "5"));
        assertEquals("7|05", at("05", 0, 0, "7"));
        assertEquals(false, PriceKeypad.press("5", 0, 0, "0").changed);
    }
}
