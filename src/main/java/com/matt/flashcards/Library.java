package com.matt.flashcards;

import java.util.List;
import java.util.Map;

/**
 * Everything the app saves: the user's decks, all their cards, and their quiz practice per day
 * (dates like "2026-10-13"). Files saved before the practice log existed load with an empty one.
 */
public record Library(List<Deck> decks, List<Card> cards, Map<String, PracticeLog.Day> practice) {

    public static final Library EMPTY = new Library(List.of(), List.of());

    public Library {
        decks = decks == null ? List.of() : List.copyOf(decks);
        cards = cards == null ? List.of() : List.copyOf(cards);
        practice = practice == null ? Map.of() : Map.copyOf(practice);
    }

    /** A library with no practice recorded yet. */
    public Library(List<Deck> decks, List<Card> cards) {
        this(decks, cards, Map.of());
    }
}
