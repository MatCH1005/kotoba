package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class WordSearchTest {

    private static final List<Card> CARDS = List.of(
            new Card("猫", "ねこ", "cat", ""),
            new Card("食べる", "たべる", "to eat", "毎日ご飯を食べる。"),
            new Card("コーヒー", "", "coffee", ""));

    private static List<String> search(String query) {
        return CARDS.stream().filter(WordSearch.matching(query)).map(Card::word).toList();
    }

    @Test
    void findsWordsByJapaneseReadingOrMeaning() {
        assertEquals(List.of("猫"), search("猫"));
        assertEquals(List.of("猫"), search("ねこ"));
        assertEquals(List.of("猫"), search("cat"));
        assertEquals(List.of("食べる"), search("eat"));
    }

    @Test
    void ignoresCaseSpacesAndKanaType() {
        assertEquals(List.of("猫"), search("  CAT "));
        assertEquals(List.of("猫"), search("ネコ"));
        assertEquals(List.of("コーヒー"), search("こーひー"));
    }

    @Test
    void aBlankSearchShowsEverythingAndANonsenseSearchShowsNothing() {
        assertEquals(3, search("").size());
        assertEquals(3, search("   ").size());
        assertTrue(search("xyz").isEmpty());
    }

    @Test
    void doesNotSearchTheExampleSentence() {
        assertFalse(search("ご飯").contains("食べる"), "examples are long and would match too much");
    }
}
