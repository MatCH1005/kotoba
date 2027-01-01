package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class PracticeSuggestionsTest {

    private static Card card(String word, MasteryLabel label) {
        return TestCards.withLabel(new Card(word, "", "meaning", ""), label);
    }

    private static List<String> words(List<Card> cards) {
        return cards.stream().map(Card::word).toList();
    }

    @Test
    void suggestsStrugglingWordsFirstThenLearningButNeverNewOrMastered() {
        List<Card> cards = List.of(
                card("猫", MasteryLabel.MASTERED),
                card("犬", MasteryLabel.NEW),
                card("水", MasteryLabel.STRUGGLING),
                card("空", MasteryLabel.LEARNING));

        assertEquals(List.of("水", "空"), words(PracticeSuggestions.weakest(cards, 5)));
    }

    @Test
    void amongStrugglingWordsTheMostMissedComeFirst() {
        Card missedTwice = new Card("海", "", "sea", "").withAnswer(false).withAnswer(false);
        Card missedThrice = new Card("山", "", "mountain", "")
                .withAnswer(false).withAnswer(false).withAnswer(false);

        assertEquals(List.of("山", "海"), words(PracticeSuggestions.weakest(List.of(missedTwice, missedThrice), 5)));
    }

    @Test
    void showsAtMostTheLimitAndNothingWhenEverythingIsMastered() {
        List<Card> cards = List.of(card("a", MasteryLabel.LEARNING), card("b", MasteryLabel.LEARNING),
                card("c", MasteryLabel.LEARNING));

        assertEquals(2, PracticeSuggestions.weakest(cards, 2).size());
        assertTrue(PracticeSuggestions.weakest(List.of(card("猫", MasteryLabel.MASTERED)), 5).isEmpty());
    }

    @Test
    void countsOnlyStrugglingAndLearningWordsForTheMoreRow() {
        List<Card> cards = List.of(
                card("猫", MasteryLabel.MASTERED), card("犬", MasteryLabel.NEW),
                card("水", MasteryLabel.STRUGGLING), card("空", MasteryLabel.LEARNING));

        assertEquals(2, PracticeSuggestions.count(cards));
    }
}
