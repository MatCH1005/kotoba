package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

class ProgressTest {

    private static Progress answers(boolean... knewIt) {
        Progress progress = Progress.NONE;
        for (boolean answer : knewIt) {
            progress = progress.withAnswer(answer);
        }
        return progress;
    }

    @Test
    void wordIsNewUntilItIsReviewed() {
        assertEquals(MasteryLabel.NEW, Progress.NONE.label());
    }

    @Test
    void oneAnswerEitherWayMakesItLearning() {
        assertEquals(MasteryLabel.LEARNING, answers(true).label());
        assertEquals(MasteryLabel.LEARNING, answers(false).label());
    }

    @Test
    void twoMissesInTheLastFourMakeItStruggling() {
        assertEquals(MasteryLabel.STRUGGLING, answers(false, false).label());
        assertEquals(MasteryLabel.STRUGGLING, answers(false, true, true, false).label());
    }

    @Test
    void fourRightInARowMakeItMastered() {
        assertEquals(MasteryLabel.LEARNING, answers(true, true, true).label());
        assertEquals(MasteryLabel.MASTERED, answers(true, true, true, true).label());
    }

    @Test
    void oldMissesStopCountingAfterFourNewerAnswers() {
        Progress progress = answers(false, false, true, true, true, true);

        assertEquals(MasteryLabel.MASTERED, progress.label());
        assertEquals(4, progress.timesCorrect());
        assertEquals(2, progress.timesWrong());
    }

    @Test
    void aMissDropsAMasteredWordToLearning() {
        assertEquals(MasteryLabel.LEARNING, answers(true, true, true, true, false).label());
    }

    @Test
    void aWrongAnswerCanBeCountedAsRightInstead() {
        Progress progress = answers(true, false, false);
        assertEquals(MasteryLabel.STRUGGLING, progress.label());

        Progress fixed = progress.withLastWrongAnswerCountedRight();

        assertEquals(MasteryLabel.LEARNING, fixed.label());
        assertEquals(2, fixed.timesCorrect());
        assertEquals(1, fixed.timesWrong());
        assertEquals(List.of(true, false, true), fixed.recentAnswers());
    }

    @Test
    void aRightAnswerOnlyCountsTowardClearingAMixUpWhenTheOtherWordWasAChoice() {
        QuizChoice today = new QuizChoice("今日", "きょう", "today");
        QuizChoice thisYear = new QuizChoice("今年", "ことし", "this year");
        QuizChoice now = new QuizChoice("今", "いま", "now");
        Progress mixedUp = Progress.NONE.withQuizAnswer(false, thisYear, List.of(today, thisYear, now));

        Progress withoutIt = mixedUp.withQuizAnswer(true, today, List.of(today, now));
        Progress withIt = mixedUp.withQuizAnswer(true, today, List.of(today, thisYear, now));

        assertEquals(0, withoutIt.mixUps().getFirst().rightInARow());
        assertEquals(1, withIt.mixUps().getFirst().rightInARow());
    }

    @Test
    void pickingTheSameWrongWordAgainStartsTheCountOver() {
        QuizChoice today = new QuizChoice("今日", "きょう", "today");
        QuizChoice thisYear = new QuizChoice("今年", "ことし", "this year");
        List<QuizChoice> choices = List.of(today, thisYear);
        Progress progress = Progress.NONE.withQuizAnswer(false, thisYear, choices)
                .withQuizAnswer(true, today, choices)
                .withQuizAnswer(false, thisYear, choices);

        assertEquals(List.of(new MixUp(thisYear, 0)), progress.mixUps(), "one pair, counting from 0 again");
    }

    @Test
    void onlyAWrongLastAnswerCanBeCountedAsRight() {
        assertThrows(IllegalStateException.class, Progress.NONE::withLastWrongAnswerCountedRight);
        assertThrows(IllegalStateException.class, () -> answers(false, true).withLastWrongAnswerCountedRight());
    }
}
