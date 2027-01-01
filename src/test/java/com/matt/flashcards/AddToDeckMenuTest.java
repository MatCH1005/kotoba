package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class AddToDeckMenuTest {

    private static final Deck FIRST_DECK = Deck.named("First deck");
    private static final DictionaryEntry RAMEN =
            new DictionaryEntry("ラーメン", "ラーメン", PartOfSpeech.NOUN, true, "ramen; Chinese-style noodles");
    private static final DictionaryEntry FRIEND =
            new DictionaryEntry("友達", "ともだち", PartOfSpeech.NOUN, true, "friend; companion");

    @Test
    void namesTheWordThatWasAdded() {
        assertEquals("Added ラーメン to First deck.",
                AddToDeckMenu.message(new WordBank.AddResult(1, 0, true), List.of(RAMEN), FIRST_DECK));
    }

    @Test
    void saysWhenTheWordIsAlreadyInTheDeck() {
        assertEquals("ラーメン is already in First deck.",
                AddToDeckMenu.message(new WordBank.AddResult(0, 1, true), List.of(RAMEN), FIRST_DECK));
    }

    @Test
    void countsSeveralWordsAndSaysWhenSavingFailed() {
        assertEquals("Added 1 word to First deck. 1 was already there.",
                AddToDeckMenu.message(new WordBank.AddResult(1, 1, true), List.of(RAMEN, FRIEND), FIRST_DECK));
        assertEquals("Couldn't save. Nothing was added.",
                AddToDeckMenu.message(new WordBank.AddResult(0, 0, false), List.of(RAMEN), FIRST_DECK));
    }
}
