package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class QuizSessionTest {

    private static final DistractorPicker PICKER = new DistractorPicker(new QuizDictionary(
            List.of(
                    new DictionaryEntry("箸", "はし", PartOfSpeech.NOUN, true, "chopsticks"),
                    new DictionaryEntry("端", "はし", PartOfSpeech.NOUN, true, "edge"),
                    new DictionaryEntry("空", "そら", PartOfSpeech.NOUN, true, "sky"),
                    new DictionaryEntry("雲", "くも", PartOfSpeech.NOUN, true, "cloud"),
                    new DictionaryEntry("飲む", "のむ", PartOfSpeech.VERB, true, "to drink")),
            Map.of()));

    private static final List<QuestionType> MEANING_ONLY = List.of(QuestionType.PICK_MEANING);

    private final Deck deck = Deck.named("Chapter 1");

    private List<Card> cards() {
        return new ArrayList<>(List.of(
                new Card("橋", "はし", "bridge", "").withDeck(deck, true),
                new Card("猫", "ねこ", "cat", "").withDeck(deck, true),
                TestCards.withLabel(new Card("水", "みず", "water", ""), MasteryLabel.MASTERED).withDeck(deck, true),
                new Card("犬", "いぬ", "dog", "")));
    }

    @Test
    void eachQuestionHasFourDifferentChoicesIncludingTheRightOne() {
        List<Card> cards = cards();
        QuizSession quiz = new QuizSession(cards, List.of(0, 1), MEANING_ONLY, PICKER, new Random(1));

        for (int i = 0; i < quiz.size(); i++) {
            QuizSession.Question question = quiz.currentQuestion();
            assertEquals(4, question.choices().size());
            assertEquals(4, Set.copyOf(question.choices()).size());
            assertEquals(quiz.currentCard().meaning(), question.choiceText(question.rightChoice()));
            quiz.answer(question.rightChoice());
            quiz.next();
        }
        assertTrue(quiz.isFinished());
    }

    @Test
    void rightAndWrongAnswersAreScoredAndUpdateTheWordsLabels() {
        List<Card> cards = cards();
        QuizSession quiz = new QuizSession(cards, List.of(0, 1), MEANING_ONLY, PICKER, new Random(2));

        int bridgeOrCat = quiz.currentQuestion().cardIndex();
        assertTrue(quiz.answer(quiz.currentQuestion().rightChoice()));
        quiz.next();
        int other = quiz.currentQuestion().cardIndex();
        int wrong = (quiz.currentQuestion().rightChoice() + 1) % 4;
        QuizChoice picked = quiz.currentQuestion().choices().get(wrong);
        assertFalse(quiz.answer(wrong));
        quiz.next();

        assertEquals(1, quiz.score());
        assertEquals(List.of(new QuizSession.Miss(other, picked)), quiz.misses());
        assertEquals(1, cards.get(bridgeOrCat).progress().timesCorrect());
        assertEquals(1, cards.get(other).progress().timesWrong());
        assertEquals(MasteryLabel.LEARNING, cards.get(other).label());
    }

    @Test
    void meaningToJapaneseQuestionsShowJapaneseWordsAsChoices() {
        List<Card> cards = cards();
        QuizSession quiz = new QuizSession(
                cards, List.of(0), List.of(QuestionType.PICK_WORD), PICKER, new Random(1));

        QuizSession.Question question = quiz.currentQuestion();
        assertEquals(QuestionType.PICK_WORD, question.type());
        assertEquals("橋", question.choiceText(question.rightChoice()));
        assertTrue(question.choices().stream().anyMatch(choice -> choice.word().equals("箸")),
                "箸 sounds the same as 橋, so it is a confusing choice");
    }

    @Test
    void choosingSeveralTypesMixesThemAcrossQuestions() {
        List<Card> cards = cards();
        QuizSession quiz = new QuizSession(cards, List.of(0, 1, 2, 3, 0, 1, 2, 3),
                List.of(QuestionType.values()), PICKER, new Random(9));
        Set<QuestionType> seen = new HashSet<>();

        while (!quiz.isFinished()) {
            seen.add(quiz.currentQuestion().type());
            quiz.answer(quiz.currentQuestion().rightChoice());
            quiz.next();
        }

        assertEquals(Set.of(QuestionType.values()), seen);
    }

    @Test
    void aQuizNeedsAtLeastOneQuestionType() {
        assertThrows(IllegalArgumentException.class,
                () -> new QuizSession(cards(), List.of(0), List.of(), PICKER, new Random(1)));
    }

    @Test
    void aWrongAnswerCanBeCountedAsRight() {
        List<Card> cards = cards();
        QuizSession quiz = new QuizSession(cards, List.of(1), MEANING_ONLY, PICKER, new Random(6));
        int wrong = (quiz.currentQuestion().rightChoice() + 1) % 4;

        quiz.answer(wrong);
        assertTrue(quiz.canCountAsRight());
        quiz.countAsRight();

        assertEquals(1, quiz.score());
        assertTrue(quiz.misses().isEmpty());
        assertEquals(1, cards.get(1).progress().timesCorrect());
        assertEquals(0, cards.get(1).progress().timesWrong());
        assertFalse(quiz.canCountAsRight(), "it can only be counted once");
        assertTrue(cards.get(1).mixUps().isEmpty(), "a misclick isn't a mix-up");
    }

    @Test
    void aWrongAnswerRemembersWhichWordWasPickedInstead() {
        List<Card> cards = cards();
        QuizSession quiz = new QuizSession(cards, List.of(0), MEANING_ONLY, PICKER, new Random(7));
        QuizSession.Question question = quiz.currentQuestion();
        int wrong = (question.rightChoice() + 1) % 4;

        quiz.answer(wrong);

        assertEquals(List.of(new MixUp(question.choices().get(wrong), 0)), cards.get(0).mixUps());
    }

    @Test
    void aMixUpQuizAlwaysOffersTheWordItWasMixedUpWith() {
        QuizChoice chopsticks = new QuizChoice("箸", "はし", "chopsticks");
        List<Card> cards = cards();
        cards.set(0, cards.get(0).withMixUps(List.of(new MixUp(chopsticks, 0))));

        for (int seed = 0; seed < 10; seed++) {
            QuizSession quiz = new QuizSession(cards, List.of(0), MEANING_ONLY, PICKER, new Random(seed), true);
            assertTrue(quiz.currentQuestion().choices().contains(chopsticks), "seed " + seed);
            assertEquals(4, Set.copyOf(quiz.currentQuestion().choices()).size(), "no choice twice");
        }
    }

    @Test
    void threeRightAnswersInARowWithTheOtherWordAmongTheChoicesClearAMixUp() {
        QuizChoice chopsticks = new QuizChoice("箸", "はし", "chopsticks");
        List<Card> cards = cards();
        cards.set(0, cards.get(0).withMixUps(List.of(new MixUp(chopsticks, 0))));

        for (int round = 1; round <= MixUp.CLEARED_AFTER; round++) {
            QuizSession quiz = new QuizSession(cards, List.of(0), MEANING_ONLY, PICKER, new Random(round), true);
            quiz.answer(quiz.currentQuestion().rightChoice());
            if (round < MixUp.CLEARED_AFTER) {
                assertEquals(round, cards.get(0).mixUps().getFirst().rightInARow());
            }
        }

        assertTrue(cards.get(0).mixUps().isEmpty());
    }

    @Test
    void aRightAnswerCannotBeCountedAsRightAgain() {
        QuizSession quiz = new QuizSession(cards(), List.of(0), MEANING_ONLY, PICKER, new Random(6));

        quiz.answer(quiz.currentQuestion().rightChoice());

        assertFalse(quiz.canCountAsRight());
        assertThrows(IllegalStateException.class, quiz::countAsRight);
    }

    @Test
    void aQuestionCanOnlyBeAnsweredOnceAndMustBeAnsweredBeforeMovingOn() {
        QuizSession quiz = new QuizSession(cards(), List.of(0), MEANING_ONLY, PICKER, new Random(3));

        assertThrows(IllegalStateException.class, quiz::next);
        quiz.answer(0);
        assertThrows(IllegalStateException.class, () -> quiz.answer(1));
    }

    @Test
    void choosesOnlyTheDecksWordsAndHonorsTheCount() {
        List<Card> cards = cards();

        List<Integer> all = QuizSession.chooseCards(
                cards, card -> card.isIn(deck), 0, QuizSession.Order.RANDOM, new Random(4));
        List<Integer> two = QuizSession.chooseCards(
                cards, card -> card.isIn(deck), 2, QuizSession.Order.RANDOM, new Random(4));

        assertEquals(Set.of(0, 1, 2), Set.copyOf(all));
        assertEquals(2, two.size());
    }

    @Test
    void moreQuestionsThanWordsRepeatEveryWordButNeverTwiceInARow() {
        List<Integer> chosen = QuizSession.chooseCards(
                cards(), card -> card.isIn(deck), 10, QuizSession.Order.RANDOM, new Random(8));

        assertEquals(10, chosen.size());
        assertEquals(Set.of(0, 1, 2), Set.copyOf(chosen));
        for (int i = 1; i < chosen.size(); i++) {
            assertFalse(chosen.get(i).equals(chosen.get(i - 1)), "same word twice in a row: " + chosen);
        }
        // Each word comes up about equally often: 10 questions over 3 words is 3 or 4 each.
        for (int word : Set.of(0, 1, 2)) {
            long times = chosen.stream().filter(index -> index == word).count();
            assertTrue(times == 3 || times == 4, word + " was asked " + times + " times");
        }
    }

    @Test
    void theNumberOfQuestionsIsCapped() {
        List<Integer> chosen = QuizSession.chooseCards(
                cards(), card -> true, 50_000, QuizSession.Order.RANDOM, new Random(8));

        assertEquals(QuizSession.MAX_QUESTIONS, chosen.size());
    }

    @Test
    void weakestFirstLeavesOutMasteredWordsWhenThereIsNoRoom() {
        List<Integer> chosen = QuizSession.chooseCards(
                cards(), card -> card.isIn(deck), 2, QuizSession.Order.WEAKEST_FIRST, new Random(5));

        assertEquals(Set.of(0, 1), Set.copyOf(chosen), "水 is Mastered, so it is asked last");
    }
}
