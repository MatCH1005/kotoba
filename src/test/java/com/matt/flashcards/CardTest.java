package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CardTest {

    @Test
    void wordAndMeaningAreRequired() {
        assertThrows(IllegalArgumentException.class, () -> new Card("  ", "", "to eat", ""));
        assertThrows(IllegalArgumentException.class, () -> new Card("食べる", "", " ", ""));
    }

    @Test
    void extraSpacesAreTrimmedAndMissingFieldsBecomeEmpty() {
        Card card = new Card("  食べる ", null, " to eat ", null);

        assertEquals("食べる", card.word());
        assertEquals("to eat", card.meaning());
        assertFalse(card.hasReading());
        assertFalse(card.hasExample());
    }

    @Test
    void editingTheTextKeepsProgressAndDecks() {
        Deck deck = Deck.named("Animals");
        Card card = new Card("猫", "ねこ", "cat", "").withDeck(deck, true).withAnswer(true);

        Card edited = card.withText("猫", "ねこ", " cat (animal) ", "猫が好きです。");

        assertEquals("cat (animal)", edited.meaning());
        assertEquals("猫が好きです。", edited.example());
        assertEquals(card.progress(), edited.progress());
        assertEquals(MasteryLabel.LEARNING, edited.label());
        assertTrue(edited.isIn(deck));
    }

    @Test
    void editingCannotBlankTheWordOrMeaning() {
        Card card = new Card("猫", "ねこ", "cat", "");

        assertThrows(IllegalArgumentException.class, () -> card.withText("猫", "ねこ", " ", ""));
        assertThrows(IllegalArgumentException.class, () -> card.withText("", "ねこ", "cat", ""));
    }

    @Test
    void summaryShowsReadingOnlyWhenThereIsOne() {
        assertEquals("食べる (たべる) — to eat", new Card("食べる", "たべる", "to eat", "").summary());
        assertEquals("ありがとう — thank you", new Card("ありがとう", "", "thank you", "").summary());
    }

    @Test
    void aReadingThatJustRepeatsTheWordIsDropped() {
        // Words imported from Anki before this rule (such as それ (それ)) are cleaned up when loaded.
        assertEquals("", new Card("それ", "それ", "that", "").reading());
        assertEquals("ねこ", new Card("猫", "ねこ", "cat", "").reading());
    }
}
