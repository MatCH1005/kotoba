package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class PastedWordsTest {

    private static final List<String> TO_EAT = List.of("食べる", "たべる", "to eat");

    @Test
    void readsTheUsualWaysOfWritingAWordList() {
        assertEquals(TO_EAT, PastedWords.wordReadingMeaning("食べる たべる to eat"));
        assertEquals(TO_EAT, PastedWords.wordReadingMeaning("食べる (たべる) - to eat"));
        assertEquals(TO_EAT, PastedWords.wordReadingMeaning("食べる（たべる）to eat"));
        assertEquals(TO_EAT, PastedWords.wordReadingMeaning("食べる【たべる】to eat"));
        assertEquals(TO_EAT, PastedWords.wordReadingMeaning("食べる　たべる　to eat"));
        assertEquals(TO_EAT, PastedWords.wordReadingMeaning("to eat - 食べる (たべる)"));
    }

    @Test
    void aWordWithoutAReadingKeepsItsWholeMeaning() {
        assertEquals(List.of("食べる", "", "to eat, to have"), PastedWords.wordReadingMeaning("食べる, to eat, to have"));
        assertEquals(List.of("ありがとう", "", "thank you"), PastedWords.wordReadingMeaning("ありがとう thank you"));
        assertEquals(List.of("猫", "", "cat"), PastedWords.wordReadingMeaning("猫: cat"));
        assertEquals(List.of("猫", "", "cat"), PastedWords.wordReadingMeaning("cat = 猫"));
    }

    @Test
    void tabSeparatedTextIsReadAsColumnsAndBlankLinesAreSkipped() {
        String quizletExport = "食べる\tto eat\n\n飲む\tto drink\n";

        assertEquals(List.of(List.of("食べる", "to eat"), List.of("飲む", "to drink")), PastedWords.read(quizletExport));
    }

    @Test
    void aLineThatCantBeReadIsKeptWhole() {
        assertEquals(List.of("just some notes", "", ""), PastedWords.wordReadingMeaning("just some notes"));
    }

    @Test
    void theImportMessageReadsNaturallyHoweverManyWordsWereNew() {
        assertEquals("5 new words.", DecksPane.importSummary(5, 0));
        assertEquals("1 new word, and 2 you already had joined the deck.", DecksPane.importSummary(1, 2));
        assertEquals("you already had all 3 words, so they joined the deck.", DecksPane.importSummary(0, 3));
        assertEquals("you already had this word, so it joined the deck.", DecksPane.importSummary(0, 1));
    }
}
