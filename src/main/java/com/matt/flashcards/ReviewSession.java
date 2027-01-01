package com.matt.flashcards;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.Predicate;
import java.util.stream.IntStream;

/**
 * One pass through some or all of the cards in shuffled order, for practice. Each card starts
 * with only the word showing; {@link #reveal()} shows the answer. Reviewing never changes a word's
 * progress; only quizzes do.
 */
public class ReviewSession {

    private final List<Card> deck;
    private final List<Integer> order;
    private int position = 0;
    private boolean revealed = false;

    /** Reviews the cards in {@code deck} that match {@code include}. */
    public ReviewSession(List<Card> deck, Predicate<Card> include, Random random) {
        this.deck = deck;
        order = new ArrayList<>(IntStream.range(0, deck.size())
                .filter(index -> include.test(deck.get(index)))
                .boxed()
                .toList());
        Collections.shuffle(order, random);
    }

    public ReviewSession(List<Card> deck, Predicate<Card> include) {
        this(deck, include, new Random());
    }

    public int size() {
        return order.size();
    }

    public boolean isFinished() {
        return position >= order.size();
    }

    public Card currentCard() {
        if (isFinished()) {
            throw new IllegalStateException("No cards left in this review.");
        }
        return deck.get(order.get(position));
    }

    /** The 1-based number of the current card, for showing "Card 3 of 10". */
    public int currentNumber() {
        return position + 1;
    }

    public boolean isRevealed() {
        return revealed;
    }

    public void reveal() {
        if (!isFinished()) {
            revealed = true;
        }
    }

    /** Moves to the next card; the answer must be shown first. */
    public void next() {
        if (!revealed) {
            throw new IllegalStateException("Show the answer before moving on.");
        }
        position++;
        revealed = false;
    }
}
