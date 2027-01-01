package com.matt.flashcards;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * A big deck taken a few words at a time: first the words the user picked to work on in the deck,
 * then the first words in deck order, until there are as many as the user chose, all of them not
 * Mastered yet. When a quiz makes one of them Mastered, the next word in the deck takes its place.
 * Nothing is locked or timed; it only narrows which words Review and Quiz use.
 */
final class StudyBatch {

    static final int DEFAULT_SIZE = 20;
    static final int STEP = 10;
    static final int SMALLEST = 10;
    static final int LARGEST = 100;

    private StudyBatch() {
    }

    /**
     * The words to work on in {@code deck}, at most {@code size}: the not-Mastered words picked in
     * it, then the first other not-Mastered words in the order they were added. Imported decks keep
     * their file's order, so a sorted deck such as Core 2000 is worked through from its first word.
     */
    static List<Card> wordsToWorkOn(List<Card> cards, Deck deck, int size) {
        Predicate<Card> notMastered = DecksPane.wordsIn(deck).and(card -> card.label() != MasteryLabel.MASTERED);
        List<Card> words = new ArrayList<>(cards.stream()
                .filter(notMastered.and(card -> card.isPickedIn(deck)))
                .limit(size)
                .toList());
        cards.stream()
                .filter(notMastered.and(card -> !card.isPickedIn(deck)))
                .limit(Math.max(0, size - words.size()))
                .forEach(words::add);
        return words;
    }

    /** {@link #wordsToWorkOn} as a filter, for Review and Quiz to keep only those words. */
    static Predicate<Card> nextWords(List<Card> cards, Deck deck, int size) {
        // By identity, so the batch is exactly these cards even if two cards are alike.
        Set<Card> batch = Collections.newSetFromMap(new IdentityHashMap<>());
        batch.addAll(wordsToWorkOn(cards, deck, size));
        return batch::contains;
    }

    /**
     * Whether picking {@code newPicks} more words in {@code deck} would leave no room: every one
     * of the {@code size} words to work on would already be one the user picked.
     */
    static boolean wouldOverfill(List<Card> cards, Deck deck, int size, int newPicks) {
        long picked = cards.stream()
                .filter(card -> card.isPickedIn(deck) && card.label() != MasteryLabel.MASTERED)
                .count();
        return picked + newPicks > size;
    }
}
