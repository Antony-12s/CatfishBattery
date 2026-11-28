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
}
