package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ReviewSessionTest {

    private static List<Card> deck() {
        return new ArrayList<>(List.of(
                new Card("猫", "ねこ", "cat", ""),
                new Card("犬", "いぬ", "dog", ""),
                new Card("水", "みず", "water", "")));
    }

    @Test
    void emptyDeckIsFinishedImmediately() {
        ReviewSession session = new ReviewSession(new ArrayList<>(), card -> true);

        assertEquals(0, session.size());
        assertTrue(session.isFinished());
    }

    @Test
    void answerIsHiddenUntilRevealedAndHiddenAgainOnTheNextCard() {
        ReviewSession session = new ReviewSession(deck(), card -> true, new Random(1));

        assertFalse(session.isRevealed());
        session.reveal();
        assertTrue(session.isRevealed());
        session.next();
        assertFalse(session.isRevealed());
        assertEquals(2, session.currentNumber());
    }

    @Test
    void cannotMoveOnBeforeTheAnswerIsShown() {
        ReviewSession session = new ReviewSession(deck(), card -> true, new Random(1));

        assertThrows(IllegalStateException.class, session::next);
    }

    @Test
    void reviewShowsEveryCardExactlyOnceThenFinishes() {
        ReviewSession session = new ReviewSession(deck(), card -> true, new Random(42));
        Set<String> seen = new HashSet<>();

        while (!session.isFinished()) {
            seen.add(session.currentCard().word());
            session.reveal();
            session.next();
        }

        assertEquals(Set.of("猫", "犬", "水"), seen);
    }

    @Test
    void reviewingOneDeckShowsOnlyItsWords() {
        Deck animals = Deck.named("Animals");
        List<Card> allCards = deck();
        allCards.replaceAll(card -> card.word().equals("水") ? card : card.withDeck(animals, true));
        ReviewSession session = new ReviewSession(allCards, card -> card.isIn(animals), new Random(3));
        Set<String> seen = new HashSet<>();

        while (!session.isFinished()) {
            seen.add(session.currentCard().word());
            session.reveal();
            session.next();
        }

        assertEquals(Set.of("猫", "犬"), seen);
    }

    @Test
    void reviewingNeverChangesProgress() {
        List<Card> cards = deck();
        List<Card> before = List.copyOf(cards);
        ReviewSession session = new ReviewSession(cards, card -> true, new Random(7));

        while (!session.isFinished()) {
            session.reveal();
            session.next();
        }

        assertEquals(before, cards);
    }
}
