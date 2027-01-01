package com.matt.flashcards;

import java.util.Locale;

/** How well the user knows a word, worked out from their recent answers. */
public enum MasteryLabel {
    NEW(0.0),
    LEARNING(0.5),
    STRUGGLING(0.25),
    MASTERED(1.0);

    private final double credit;

    MasteryLabel(double credit) {
        this.credit = credit;
    }

    /** The label's name in the chosen language, such as "Struggling". */
    public String displayName() {
        return Text.get("mastery." + name().toLowerCase(Locale.ROOT));
    }

    /** How much a word with this label counts toward its deck being learned, from 0 to 1. */
    public double credit() {
        return credit;
    }

    @Override
    public String toString() {
        return displayName();
    }
}
