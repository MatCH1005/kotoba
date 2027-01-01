package com.matt.flashcards;

import java.util.Collection;

/**
 * How far along a group of words is: how many have each label, and an overall "% learned" where
 * each word counts by its label (New 0%, Struggling 25%, Learning 50%, Mastered 100%).
 */
public record DeckProgress(int newCount, int learningCount, int strugglingCount, int masteredCount) {

    public static DeckProgress of(Collection<Card> cards) {
        int newCount = 0;
        int learning = 0;
        int struggling = 0;
        int mastered = 0;
        for (Card card : cards) {
            switch (card.label()) {
                case NEW -> newCount++;
                case LEARNING -> learning++;
                case STRUGGLING -> struggling++;
                case MASTERED -> mastered++;
            }
        }
        return new DeckProgress(newCount, learning, struggling, mastered);
    }

    public int total() {
        return newCount + learningCount + strugglingCount + masteredCount;
    }

    public int count(MasteryLabel label) {
        return switch (label) {
            case NEW -> newCount;
            case LEARNING -> learningCount;
            case STRUGGLING -> strugglingCount;
            case MASTERED -> masteredCount;
        };
    }

    /** The share of the deck that is learned, from 0 to 1; an empty deck is 0. */
    public double fractionLearned() {
        if (total() == 0) {
            return 0;
        }
        double credit = 0;
        for (MasteryLabel label : MasteryLabel.values()) {
            credit += count(label) * label.credit();
        }
        return credit / total();
    }

    /** {@link #fractionLearned()} as a whole-number percentage, rounded to the nearest. */
    public int percentLearned() {
        return (int) Math.round(fractionLearned() * 100);
    }
}
