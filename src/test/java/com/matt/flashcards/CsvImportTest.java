package com.matt.flashcards;

import static com.matt.flashcards.ImportColumn.EXAMPLE;
import static com.matt.flashcards.ImportColumn.MEANING;
import static com.matt.flashcards.ImportColumn.READING;
import static com.matt.flashcards.ImportColumn.SKIP;
import static com.matt.flashcards.ImportColumn.WORD;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class CsvImportTest {

    private final Deck deck = Deck.named("Import test");

    @Test
    void recognizesAHeaderRow() {
        assertTrue(CsvImport.looksLikeHeader(List.of("Word", "Reading", "Meaning")));
        assertTrue(CsvImport.looksLikeHeader(List.of("Japanese", "English")));
        assertFalse(CsvImport.looksLikeHeader(List.of("食べる", "たべる", "to eat")));
    }

    @Test
    void guessesColumnsFromHeaderNamesInAnyOrder() {
        assertEquals(
                List.of(MEANING, SKIP, WORD, READING),
                CsvImport.guessColumns(List.of("English", "Notes", "Kanji", "Kana"), 4, true));
    }

    @Test
    void guessesTheUsualOrderWhenThereIsNoHeader() {
        assertEquals(List.of(WORD, MEANING), CsvImport.guessColumns(List.of("猫", "cat"), 2, false));
        assertEquals(
                List.of(WORD, READING, MEANING),
                CsvImport.guessColumns(List.of("猫", "ねこ", "cat"), 3, false));
        assertEquals(
                List.of(WORD, READING, MEANING, EXAMPLE, SKIP),
                CsvImport.guessColumns(List.of("a", "b", "c", "d", "e"), 5, false));
    }

    @Test
    void wordAndMeaningColumnsAreRequiredExactlyOnce() {
        assertNull(CsvImport.problemWith(List.of(WORD, READING, MEANING)));
        assertEquals("Choose which column is the Meaning.", CsvImport.problemWith(List.of(WORD, READING)));
        assertEquals(
                "Only one column can be the Word.", CsvImport.problemWith(List.of(WORD, WORD, MEANING)));
    }

    @Test
    void importsGoodRowsIntoTheDeckAsNewAndSkipsRowsMissingAMeaning() {
        List<List<String>> rows = List.of(
                List.of("word", "reading", "meaning"),
                List.of("猫", "ねこ", "cat"),
                List.of("犬", "いぬ", "dog"),
                List.of("水", "みず", ""),
                List.of("学校", "がっこう", "school"),
                List.of("ありがとう", "", "thank you"));

        CsvImport.Plan plan = CsvImport.plan(rows, true, List.of(WORD, READING, MEANING), deck, List.of());

        assertEquals(4, plan.cards().size());
        assertEquals(1, plan.missingWordOrMeaning());
        assertEquals(0, plan.duplicates());
        assertTrue(plan.cards().stream().allMatch(card -> card.isIn(deck)));
        assertTrue(plan.cards().stream().allMatch(card -> card.label() == MasteryLabel.NEW));
        assertEquals("ねこ", plan.cards().getFirst().reading());
    }

    @Test
    void skipsWordsTheDeckAlreadyHasAndRepeatsWithinTheFile() {
        Deck otherDeck = Deck.named("Other");
        List<Card> existing = List.of(
                new Card("猫", "ねこ", "cat", "").withDeck(deck, true),
                new Card("犬", "いぬ", "dog", "").withDeck(otherDeck, true));
        List<List<String>> rows = List.of(
                List.of("猫", "ねこ", "cat"),
                List.of("犬", "いぬ", "dog"),
                List.of("犬", "いぬ", "dog again"));

        CsvImport.Plan plan = CsvImport.plan(rows, false, List.of(WORD, READING, MEANING), deck, existing);

        assertEquals(List.of("犬"), plan.cards().stream().map(Card::word).toList());
        assertEquals(2, plan.duplicates());
    }

    @Test
    void shortRowsAreTreatedAsHavingEmptyCells() {
        List<List<String>> rows = List.of(List.of("猫", "cat"), List.of("犬"));

        CsvImport.Plan plan = CsvImport.plan(rows, false, List.of(WORD, MEANING, EXAMPLE), deck, List.of());

        assertEquals(1, plan.cards().size());
        assertEquals("", plan.cards().getFirst().example());
        assertEquals(1, plan.missingWordOrMeaning());
    }

    @Test
    void aReadingThatJustRepeatsTheWordIsLeftEmpty() {
        // Anki decks often fill the reading of kana-only words with the word itself.
        List<List<String>> rows = List.of(List.of("それ", "それ", "that"));
        List<Card> existing = List.of(new Card("それ", "", "that", "").withDeck(deck, true));

        CsvImport.Plan withoutExisting = CsvImport.plan(rows, false, List.of(WORD, READING, MEANING), deck, List.of());
        CsvImport.Plan withExisting = CsvImport.plan(rows, false, List.of(WORD, READING, MEANING), deck, existing);

        assertEquals("", withoutExisting.cards().getFirst().reading());
        assertEquals(1, withExisting.duplicates());
    }
}
