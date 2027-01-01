package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class DeckProgressTest {

    private static Card cardWith(String word, MasteryLabel label) {
        Card card = new Card(word, "", "meaning", "");
        return TestCards.withLabel(card, label);
    }

    @Test
    void anEmptyDeckIsZeroPercent() {
        DeckProgress progress = DeckProgress.of(List.of());

        assertEquals(0, progress.total());
        assertEquals(0, progress.percentLearned());
    }

    @Test
    void countsWordsByLabel() {
        DeckProgress progress = DeckProgress.of(List.of(
                cardWith("a", MasteryLabel.NEW),
                cardWith("b", MasteryLabel.NEW),
                cardWith("c", MasteryLabel.LEARNING),
                cardWith("d", MasteryLabel.STRUGGLING),
                cardWith("e", MasteryLabel.MASTERED)));

        assertEquals(new DeckProgress(2, 1, 1, 1), progress);
        assertEquals(5, progress.total());
    }

    @Test
    void eachLabelCountsByItsWeight() {
        assertEquals(0, DeckProgress.of(List.of(cardWith("a", MasteryLabel.NEW))).percentLearned());
        assertEquals(25, DeckProgress.of(List.of(cardWith("a", MasteryLabel.STRUGGLING))).percentLearned());
        assertEquals(50, DeckProgress.of(List.of(cardWith("a", MasteryLabel.LEARNING))).percentLearned());
        assertEquals(100, DeckProgress.of(List.of(cardWith("a", MasteryLabel.MASTERED))).percentLearned());
    }

    @Test
    void percentIsTheAverageRoundedToTheNearestWholeNumber() {
        // (100 + 50 + 0 + 0) / 4 = 37.5, which rounds to 38.
        DeckProgress progress = DeckProgress.of(List.of(
                cardWith("猫", MasteryLabel.MASTERED),
                cardWith("犬", MasteryLabel.LEARNING),
                cardWith("学校", MasteryLabel.NEW),
                cardWith("ありがとう", MasteryLabel.NEW)));

        assertEquals(38, progress.percentLearned());
    }
}
