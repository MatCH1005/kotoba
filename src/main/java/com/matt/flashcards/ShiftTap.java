package com.matt.flashcards;

import javafx.scene.input.KeyCode;

/**
 * Notices Shift pressed and released on its own, with no other key or click in between. Shift
 * with a letter (a capital) or with a click (selecting text) doesn't count.
 */
final class ShiftTap {

    private boolean onlyShiftSoFar;

    /** A key went down. */
    void pressed(KeyCode key) {
        onlyShiftSoFar = key == KeyCode.SHIFT;
    }

    /**
     * A key came up.
     *
     * @return true if it was Shift, tapped on its own
     */
    boolean released(KeyCode key) {
        boolean tapped = key == KeyCode.SHIFT && onlyShiftSoFar;
        onlyShiftSoFar = false;
        return tapped;
    }

    /** Something else happened in between, such as a mouse click, so the tap doesn't count. */
    void interrupted() {
        onlyShiftSoFar = false;
    }
}
