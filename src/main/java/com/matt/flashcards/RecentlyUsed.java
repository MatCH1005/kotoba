package com.matt.flashcards;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * What Home's quick tiles show (the essential pages, plus the deck the user opened last) and its
 * greeting, in the style of a music app's home. The last opened deck is remembered in settings,
 * so it survives a restart.
 */
final class RecentlyUsed {

    private static final String DECK = "recent.deck.";

    /** The essential pages for the first row of tiles: studying, then learning. */
    private static final List<NavMenu.Page> STUDY_PAGES = List.of(NavMenu.Page.REVIEW, NavMenu.Page.QUIZ,
            NavMenu.Page.GRAMMAR, NavMenu.Page.KANA);
    /** The second row: Decks, then (after the last deck) the pages for real Japanese. */
    private static final List<NavMenu.Page> MORE_PAGES = List.of(NavMenu.Page.DICTIONARY, NavMenu.Page.IMMERSION);

    /** One quick tile: a page or one of the user's decks. */
    record Item(NavMenu.Page page, Deck deck) {

        static Item of(NavMenu.Page page) {
            return new Item(page, null);
        }

        static Item of(Deck deck) {
            return new Item(null, deck);
        }

        boolean isDeck() {
            return deck != null;
        }
    }

    private RecentlyUsed() {
    }

    /** Remembers that {@code deck} was just opened. */
    static void opened(AppSettings settings, Deck deck) {
        String key = DECK + deck.id();
        double newest = settings.numbersStartingWith(DECK).values().stream()
                .mapToDouble(Double::doubleValue).max().orElse(0);
        // Already the newest: no need to rewrite the settings file.
        if (newest == 0 || settings.number(key, -1) != newest) {
            settings.setNumber(key, newest + 1);
        }
    }

    /** The deck opened most recently that still exists, if any. */
    static Optional<Deck> lastDeck(AppSettings settings, List<Deck> decks) {
        return settings.numbersStartingWith(DECK).entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .map(entry -> decks.stream().filter(deck -> deck.id().equals(entry.getKey())).findFirst())
                .flatMap(Optional::stream)
                .findFirst();
    }

    /**
     * Home's tiles, only the essential ones, four to a row: Review, Quiz, Grammar, Kana, then
     * Decks, the deck opened last (if there is one), Dictionary, and Immersion. Other pages are
     * in the ☰ menu and the search.
     */
    static List<Item> tiles(AppSettings settings, List<Deck> decks) {
        List<Item> tiles = new ArrayList<>(STUDY_PAGES.stream().map(Item::of).toList());
        tiles.add(Item.of(NavMenu.Page.DECKS));
        lastDeck(settings, decks).map(Item::of).ifPresent(tiles::add);
        MORE_PAGES.stream().map(Item::of).forEach(tiles::add);
        return tiles;
    }

    /**
     * A greeting for the time of day, in Japanese with the chosen language beside it, like a music
     * app's "Good evening".
     */
    static String greeting(LocalTime time) {
        if (time.isBefore(LocalTime.NOON) && !time.isBefore(LocalTime.of(4, 0))) {
            return "おはよう  " + Text.get("greeting.morning");
        }
        if (time.isBefore(LocalTime.of(18, 0)) && !time.isBefore(LocalTime.NOON)) {
            return "こんにちは  " + Text.get("greeting.afternoon");
        }
        return "こんばんは  " + Text.get("greeting.evening");
    }
}
