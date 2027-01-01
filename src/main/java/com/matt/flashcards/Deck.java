package com.matt.flashcards;

import java.util.UUID;

/**
 * A named group of cards, like a folder. A card can be in several decks. The id never changes, so
 * renaming a deck does not touch its cards.
 */
public record Deck(String id, String name) {

    /** The id of "All words", which stands for every word in deck pickers and is never saved. */
    static final String ALL_WORDS_ID = "all-words";

    public Deck {
        name = name == null ? "" : name.strip();
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("A deck needs an id.");
        }
        if (name.isEmpty()) {
            throw new IllegalArgumentException(Text.get("deck.needName"));
        }
    }

    /**
     * The deck's name. "All words" isn't one of the user's decks but part of the app, so it is
     * named in the chosen language; the user's decks keep the names they gave them.
     */
    @Override
    public String name() {
        return ALL_WORDS_ID.equals(id) ? Text.get("deck.allWords") : name;
    }

    /** A new deck with a fresh id. */
    public static Deck named(String name) {
        return new Deck(UUID.randomUUID().toString(), name);
    }

    public Deck withName(String newName) {
        return new Deck(id, newName);
    }
}
