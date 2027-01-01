package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

class StudyBatchTest {

    private final Deck core = Deck.named("Core 2000");
    private final Deck other = Deck.named("Other");

    @Test
    void takesTheFirstWordsInDeckOrder() {
        List<Card> cards = numberedWords(30, core);

        assertEquals(List.of("word 1", "word 2", "word 3"), wordsIn(cards, StudyBatch.nextWords(cards, core, 3)));
    }

    @Test
    void aMasteredWordMakesRoomForTheNextOne() {
        List<Card> cards = numberedWords(30, core);
        cards.set(1, TestCards.withLabel(cards.get(1), MasteryLabel.MASTERED));
        // Learning and Struggling words stay in the batch until they are Mastered.
        cards.set(2, TestCards.withLabel(cards.get(2), MasteryLabel.STRUGGLING));

        assertEquals(List.of("word 1", "word 3", "word 4"), wordsIn(cards, StudyBatch.nextWords(cards, core, 3)));
    }

    @Test
    void onlyUsesWordsInTheChosenDeck() {
        List<Card> cards = new ArrayList<>(numberedWords(2, other));
        cards.addAll(numberedWords(2, core).stream().map(card -> card.withText("core " + card.word(), "", "x", "")).toList());

        assertEquals(List.of("core word 1", "core word 2"), wordsIn(cards, StudyBatch.nextWords(cards, core, 5)));
    }

    @Test
    void aFullyMasteredDeckGivesAnEmptyBatch() {
        List<Card> cards = new ArrayList<>(numberedWords(3, core).stream()
                .map(card -> TestCards.withLabel(card, MasteryLabel.MASTERED)).toList());

        assertEquals(List.of(), wordsIn(cards, StudyBatch.nextWords(cards, core, 20)));
    }

    @Test
    void pickedWordsComeFirstAndBumpTheLastAutomaticOne() {
        List<Card> cards = numberedWords(30, core);
        cards.set(24, cards.get(24).withPicked(core, true));

        assertEquals(List.of("word 25", "word 1", "word 2"),
                StudyBatch.wordsToWorkOn(cards, core, 3).stream().map(Card::word).toList());
        assertEquals(List.of("word 1", "word 2", "word 25"), wordsIn(cards, StudyBatch.nextWords(cards, core, 3)),
                "Quiz and Review use the picked word too");
    }

    @Test
    void aPickOnlyCountsInTheDeckItWasPickedIn() {
        List<Card> cards = numberedWords(30, core);
        cards.set(24, cards.get(24).withPicked(other, true));

        assertEquals(List.of("word 1", "word 2", "word 3"), wordsIn(cards, StudyBatch.nextWords(cards, core, 3)));
    }

    @Test
    void aMasteredPickLeavesTheListLikeAnyOtherWord() {
        List<Card> cards = numberedWords(30, core);
        cards.set(24, TestCards.withLabel(cards.get(24).withPicked(core, true), MasteryLabel.MASTERED));

        assertEquals(List.of("word 1", "word 2", "word 3"), wordsIn(cards, StudyBatch.nextWords(cards, core, 3)));
        assertTrue(cards.get(24).isPickedIn(core), "quiz answers keep the pick");
    }

    @Test
    void picksCanFillTheListButNotGoPastIt() {
        List<Card> cards = numberedWords(30, core);
        cards.set(10, cards.get(10).withPicked(core, true));
        cards.set(11, cards.get(11).withPicked(core, true));

        assertFalse(StudyBatch.wouldOverfill(cards, core, 3, 1), "a third pick fills the list");
        assertTrue(StudyBatch.wouldOverfill(cards, core, 3, 2), "a fourth would push past it");
    }

    @Test
    void removingAWordFromADeckAlsoUnpicksItThere() {
        Card card = new Card("猫", "ねこ", "cat", "").withDeck(core, true).withPicked(core, true);

        assertFalse(card.withDeck(core, false).isPickedIn(core));
        assertTrue(card.withText("猫", "ねこ", "a cat", "").isPickedIn(core), "editing keeps the pick");
    }

    private static List<Card> numberedWords(int count, Deck deck) {
        List<Card> cards = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            cards.add(new Card("word " + i, "", "meaning " + i, "").withDeck(deck, true));
        }
        return cards;
    }

    private static List<String> wordsIn(List<Card> cards, Predicate<Card> batch) {
        return cards.stream().filter(batch).map(Card::word).toList();
    }
}
