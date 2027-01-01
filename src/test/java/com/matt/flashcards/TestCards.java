package com.matt.flashcards;

/** Helpers for building test cards that already have a label, the way quizzes would give it. */
final class TestCards {

    private TestCards() {
    }

    /** {@code card} after the fewest quiz answers that earn {@code label}. */
    static Card withLabel(Card card, MasteryLabel label) {
        return switch (label) {
            case NEW -> card;
            case LEARNING -> card.withAnswer(true);
            case STRUGGLING -> card.withAnswer(false).withAnswer(false);
            case MASTERED -> card.withAnswer(true).withAnswer(true).withAnswer(true).withAnswer(true);
        };
    }
}
