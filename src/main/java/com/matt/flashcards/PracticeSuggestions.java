package com.matt.flashcards;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Picks which of the user's words most need practice, for the Home page. */
final class PracticeSuggestions {

    /**
     * The order words are suggested in: missed words first, then ones being learned. Only words
     * quizzed and not yet known are suggested; New words haven't been tried, and Mastered ones
     * don't need it.
     */
    private static final Map<MasteryLabel, Integer> PRIORITY = Map.of(
            MasteryLabel.STRUGGLING, 0,
            MasteryLabel.LEARNING, 1);

    private PracticeSuggestions() {
    }

    /** How many words could be suggested in all: every Struggling or Learning word. */
    static int count(List<Card> cards) {
        return (int) cards.stream().filter(card -> PRIORITY.containsKey(card.label())).count();
    }

    /** Up to {@code limit} words to practice, most urgent first; within a label, most missed first. */
    static List<Card> weakest(List<Card> cards, int limit) {
        return cards.stream()
                .filter(card -> PRIORITY.containsKey(card.label()))
                .sorted(Comparator.<Card>comparingInt(card -> PRIORITY.get(card.label()))
                        .thenComparing(Comparator.<Card>comparingInt(
                                card -> card.progress().timesWrong()).reversed()))
                .limit(limit)
                .toList();
    }
}
