package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class AppSearchTest {

    private final Deck core = Deck.named("Core 2000");
    private final Deck beginner = Deck.named("Beginner essentials");
    private final List<Card> cards = List.of(
            new Card("猫", "ねこ", "cat", "").withDeck(core, true),
            new Card("水", "みず", "water", "").withDeck(core, true));

    private List<Object> places(String query) {
        return AppSearch.find(query, cards, List.of(core, beginner)).stream().map(AppSearch.Result::target).toList();
    }

    @Test
    void findsPagesByNameJapaneseNameOrWhatTheyAreFor() {
        assertEquals(List.of(NavMenu.Page.QUIZ), places("quiz"));
        assertEquals(List.of(NavMenu.Page.DICTIONARY), places("辞書"));
        assertEquals(List.of(NavMenu.Page.REVIEW), places("flashcards"));
    }

    @Test
    void findsDecksByNameWithTheirWordCount() {
        List<AppSearch.Result> found = AppSearch.find("core", cards, List.of(core, beginner));

        assertEquals(List.of(core), found.stream().map(AppSearch.Result::target).toList());
        assertEquals("2 words", found.getFirst().detail());
    }

    @Test
    void wordsAreNotSearchedOnlyPlacesToGo() {
        assertEquals(List.of(), places("cat"));
    }

    @Test
    void aBlankSearchFindsNothing() {
        assertEquals(List.of(), places("  "));
    }
}
