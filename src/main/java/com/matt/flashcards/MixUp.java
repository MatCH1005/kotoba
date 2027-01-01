package com.matt.flashcards;

/**
 * A word the user mixed up with another: in a quiz they picked {@code with} instead of the right
 * answer. Each time they then get the word right with {@code with} among the choices,
 * {@code rightInARow} goes up; at {@link #CLEARED_AFTER} the mix-up is gone.
 */
public record MixUp(QuizChoice with, int rightInARow) {

    /** How many right answers in a row, with the other word among the choices, clear a mix-up. */
    static final int CLEARED_AFTER = 3;

    /** Whether {@code choice} is the word this was mixed up with (same word and reading). */
    boolean isWith(QuizChoice choice) {
        return with.word().equals(choice.word()) && with.reading().equals(choice.reading());
    }
}
