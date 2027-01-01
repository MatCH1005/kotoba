package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class KanjiSuggestionsTest {

    private static KanjiSuggestions suggestions;

    @BeforeAll
    static void loadTheRealDictionary() throws IOException {
        suggestions = JapaneseDictionary.load().kanjiSuggestions();
    }

    private static List<String> texts(String typed) {
        return suggestions.forKana(typed).stream().map(KanjiSuggestions.Suggestion::text).toList();
    }

    @Test
    void suggestsTheWordsReadThatWay() {
        List<String> kanji = texts("かんじ");

        assertTrue(kanji.subList(0, 3).contains("漢字"), kanji.toString());
        assertTrue(kanji.contains("感じ"), kanji.toString());
        assertTrue(kanji.contains("幹事"), kanji.toString());
    }

    @Test
    void suggestsConjugatedForms() {
        assertTrue(texts("たべた").contains("食べた"), texts("たべた").toString());
        assertTrue(texts("いった").contains("行った"), texts("いった").toString());
        assertTrue(texts("いった").contains("言った"), texts("いった").toString());
        assertTrue(texts("たかかった").contains("高かった"), texts("たかかった").toString());
        assertTrue(texts("べんきょうした").contains("勉強した"), texts("べんきょうした").toString());
    }

    @Test
    void kurusChangingReadingStillGetsItsKanji() {
        assertTrue(texts("きた").contains("来た"), texts("きた").toString());
        assertTrue(texts("こない").contains("来ない"), texts("こない").toString());
    }

    @Test
    void aLongerStretchGetsSuggestionsForTheWordAtItsEnd() {
        KanjiSuggestions.Suggestion first = suggestions.forKana("わたしはがくせい").getFirst();

        assertEquals("学生", first.text());
        assertEquals(4, first.replaces(), "replaces がくせい, not the whole stretch");
    }

    @Test
    void onlyTheKanaAtTheEndOfTheTextCounts() {
        assertEquals("かんじ", KanjiSuggestions.trailingHiragana("I like かんじ"));
        assertEquals("", KanjiSuggestions.trailingHiragana("漢字"));
        assertTrue(suggestions.forKana("hello").isEmpty());
    }
}
