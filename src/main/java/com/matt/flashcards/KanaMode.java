package com.matt.flashcards;

/**
 * What typing in a box turns into: English as typed (A), hiragana (あ), or katakana (ア). The
 * switch beside a box cycles A → あ → ア → A, by clicking it or by tapping Shift.
 */
enum KanaMode {
    LATIN("A"),
    HIRAGANA("あ"),
    KATAKANA("ア");

    private final String label;

    KanaMode(String label) {
        this.label = label;
    }

    /** What the switch shows for this mode. */
    String label() {
        return label;
    }

    /** The mode a click or a Shift tap moves to. */
    KanaMode next() {
        return values()[(ordinal() + 1) % values().length];
    }

    /** One box's mode. */
    static final class Switch {

        private KanaMode mode = LATIN;

        KanaMode mode() {
            return mode;
        }

        /** A click on the switch, or a Shift tap: A → あ → ア → A. */
        KanaMode cycle() {
            mode = mode.next();
            return mode;
        }
    }
}
