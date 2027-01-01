package com.matt.flashcards;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * The search bar at the top of every page, for getting somewhere: one query finds the app's pages
 * (by name, Japanese name, or what they're for, so "flashcards" finds Review) and the user's decks.
 */
final class AppSearch {

    /** What a result is, with the label shown beside it. */
    enum Kind {
        PAGE,
        DECK;

        String label() {
            return Text.get("search.kind." + name().toLowerCase(Locale.ROOT));
        }
    }

    /**
     * One place found.
     *
     * @param target what opening it opens: a {@link NavMenu.Page} or a {@link Deck}, depending on {@code kind}
     */
    record Result(Kind kind, String title, String detail, Object target) {
    }

    private AppSearch() {
    }

    /** The pages, then the decks, that {@code query} names; nothing for a blank query. */
    static List<Result> find(String query, List<Card> cards, List<Deck> decks) {
        String wanted = WordSearch.normalize(query);
        if (wanted.isEmpty()) {
            return List.of();
        }
        Predicate<String> contains = text -> WordSearch.normalize(text).contains(wanted);
        List<Result> results = new ArrayList<>();
        for (NavMenu.Page page : NavMenu.Page.values()) {
            if (contains.test(page.displayName()) || contains.test(page.japaneseName()) || contains.test(page.purpose())) {
                results.add(new Result(Kind.PAGE, page.displayName() + "  " + page.japaneseName(), page.purpose(), page));
            }
        }
        for (Deck deck : decks) {
            if (contains.test(deck.name())) {
                results.add(new Result(Kind.DECK, deck.name(), countWords(cards, deck), deck));
            }
        }
        return results;
    }

    private static String countWords(List<Card> cards, Deck deck) {
        return Text.count("count.words", cards.stream().filter(card -> card.isIn(deck)).count());
    }
}
