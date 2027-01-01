package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javafx.scene.input.KeyCode;
import org.junit.jupiter.api.Test;

class ShiftTapTest {

    @Test
    void shiftPressedAndReleasedOnItsOwnIsATap() {
        ShiftTap tap = new ShiftTap();
        tap.pressed(KeyCode.SHIFT);

        assertTrue(tap.released(KeyCode.SHIFT));
    }

    @Test
    void typingACapitalLetterIsNotATap() {
        ShiftTap tap = new ShiftTap();
        tap.pressed(KeyCode.SHIFT);
        tap.pressed(KeyCode.A);
        tap.released(KeyCode.A);

        assertFalse(tap.released(KeyCode.SHIFT), "Shift+A types a capital, it doesn't switch");
    }

    @Test
    void shiftClickToSelectTextIsNotATap() {
        ShiftTap tap = new ShiftTap();
        tap.pressed(KeyCode.SHIFT);
        tap.interrupted();

        assertFalse(tap.released(KeyCode.SHIFT));
    }

    @Test
    void otherKeysAreNotTaps() {
        ShiftTap tap = new ShiftTap();
        tap.pressed(KeyCode.N);

        assertFalse(tap.released(KeyCode.N));
    }

    @Test
    void aTapAfterTypingStillCounts() {
        ShiftTap tap = new ShiftTap();
        tap.pressed(KeyCode.C);
        tap.released(KeyCode.C);
        tap.pressed(KeyCode.SHIFT);

        assertTrue(tap.released(KeyCode.SHIFT));
    }
}
