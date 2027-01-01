package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class StatsReportTest {

    /** A Wednesday, so "this week" started on Monday the 2nd and "this month" on the 1st. */
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 4);

    private final Deck firstDeck = Deck.named("First deck");

    private static Optional<StatsReport.StatCard> card(List<StatsReport.StatCard> cards, String caption) {
        return cards.stream().filter(card -> card.caption().equals(caption)).findFirst();
    }

    private static PracticeLog answers(LocalDate day, int right, int wrong) {
        PracticeLog log = new PracticeLog();
        record(log, day, right, wrong);
        return log;
    }

    private static void record(PracticeLog log, LocalDate day, int right, int wrong) {
        for (int i = 0; i < right; i++) {
            log.recordAnswer(day, true);
        }
        for (int i = 0; i < wrong; i++) {
            log.recordAnswer(day, false);
        }
    }

    private List<StatsReport.StatCard> report(StatsReport.Period period, PracticeLog log, List<Card> cards) {
        return StatsReport.cards(period, TODAY, log, cards, List.of(firstDeck), 20, List.of(3, 1), 10, "n5-04");
    }

    @Test
    void thePracticeCardsCountOnlyTheChosenTime() {
        PracticeLog log = answers(TODAY, 18, 6);
        record(log, LocalDate.of(2026, 11, 1), 5, 5);
        record(log, LocalDate.of(2026, 10, 20), 30, 0);

        assertEquals("24", card(report(StatsReport.Period.WEEK, log, List.of()), "This week you answered")
                .orElseThrow().big(), "only since Monday");
        assertEquals("34", card(report(StatsReport.Period.MONTH, log, List.of()), "This month you answered")
                .orElseThrow().big(), "since the 1st");
        assertEquals("64", card(report(StatsReport.Period.ALL_TIME, log, List.of()), "Since you started, you answered")
                .orElseThrow().big());
    }

    @Test
    void practiceShowsTheShareRightTheBestDayAndGoalDays() {
        PracticeLog log = answers(TODAY, 18, 6);
        record(log, LocalDate.of(2026, 11, 3), 5, 0);

        List<StatsReport.StatCard> cards = report(StatsReport.Period.WEEK, log, List.of());

        assertEquals("79%", card(cards, "You got").orElseThrow().big(), "23 of 29");
        StatsReport.StatCard best = card(cards, "Your best day").orElseThrow();
        assertEquals("Nov 4", best.big());
        assertEquals("24 questions", best.unit());
        assertEquals("a Wednesday", best.note());
        assertEquals("1", card(cards, "You met your daily goal on").orElseThrow().big(), "24 ≥ 20, but 5 isn't");
    }

    @Test
    void wordCardsShowTheStrongestDeckTheMostMissedWordAndAMixUp() {
        QuizChoice thisYear = new QuizChoice("今年", "ことし", "this year");
        Card today = TestCards.withLabel(new Card("今日", "きょう", "today", "").withDeck(firstDeck, true),
                MasteryLabel.STRUGGLING).withMixUps(List.of(new MixUp(thisYear, 0)));
        Card cat = TestCards.withLabel(new Card("猫", "ねこ", "cat", "").withDeck(firstDeck, true), MasteryLabel.MASTERED);

        List<StatsReport.StatCard> cards = report(StatsReport.Period.ALL_TIME, new PracticeLog(), List.of(today, cat));

        assertEquals("1", card(cards, "So far you've mastered").orElseThrow().big());
        assertEquals("First deck", card(cards, "Your strongest deck").orElseThrow().big());
        StatsReport.StatCard missed = card(cards, "Your most-missed word").orElseThrow();
        assertEquals("今日", missed.big());
        assertTrue(missed.note().startsWith("missed 2 times"), missed.note());
        assertEquals("今日 ↔ 今年", card(cards, "A mix-up to watch").orElseThrow().big());
        assertEquals("4 of 20", card(cards, "Grammar lessons finished").orElseThrow().big());
    }

    @Test
    void withNothingYetOnlyTheStartingCardsShowAndSayWhatToDo() {
        List<StatsReport.StatCard> cards = StatsReport.cards(StatsReport.Period.WEEK, TODAY, new PracticeLog(),
                List.of(), List.of(), 20, List.of(0, 0), 10, "n5-01");

        assertEquals(List.of("This week you answered", "Grammar lessons finished", "That's all for this week"),
                cards.stream().map(StatsReport.StatCard::caption).toList());
        assertTrue(cards.getFirst().note().contains("Take a quiz"), cards.getFirst().note());
        assertFalse(cards.get(1).note().isBlank());
    }

    @Test
    void theLastCardClosesTheStoryForTheChosenTime() {
        assertEquals("That's all for this month", report(StatsReport.Period.MONTH, new PracticeLog(), List.of())
                .getLast().caption());
        assertEquals("That's all so far", report(StatsReport.Period.ALL_TIME, new PracticeLog(), List.of())
                .getLast().caption());
    }

    @Test
    void theWeekShowsSevenDayBarsWithTheBestDayPickedOut() {
        PracticeLog log = answers(TODAY, 18, 6);
        record(log, LocalDate.of(2026, 11, 2), 5, 0);
        List<StatsReport.StatCard> cards = report(StatsReport.Period.WEEK, log, List.of());

        StatsReport.Bars week = (StatsReport.Bars) cards.getFirst().picture();
        assertEquals(List.of(5, 0, 24, 0, 0, 0, 0), week.values(), "Monday to Sunday, the rest of the week still 0");
        assertEquals(List.of("M", "T", "W", "T", "F", "S", "S"), week.labels());
        assertEquals(2, ((StatsReport.Bars) card(cards, "Your best day").orElseThrow().picture()).highlight(),
                "Wednesday");
        assertEquals(0.79, ((StatsReport.Ring) card(cards, "You got").orElseThrow().picture()).fraction(), 0.01);
    }

    @Test
    void eachCardOffersWhatToDoNext() {
        QuizChoice thisYear = new QuizChoice("今年", "ことし", "this year");
        Card today = TestCards.withLabel(new Card("今日", "きょう", "today", "").withDeck(firstDeck, true),
                MasteryLabel.STRUGGLING).withMixUps(List.of(new MixUp(thisYear, 0)));
        Card cat = TestCards.withLabel(new Card("猫", "ねこ", "cat", "").withDeck(firstDeck, true), MasteryLabel.MASTERED);

        List<StatsReport.StatCard> cards = report(StatsReport.Period.WEEK, answers(TODAY, 3, 1), List.of(today, cat));

        assertEquals(StatsReport.ActionKind.QUIZ, cards.getFirst().action().kind());
        StatsReport.Action deck = card(cards, "Your strongest deck").orElseThrow().action();
        assertEquals("Open First deck", deck.label());
        assertEquals(firstDeck, deck.deck());
        assertEquals(today, card(cards, "Your most-missed word").orElseThrow().action().card());
        assertEquals(StatsReport.ActionKind.QUIZ_MIX_UPS, card(cards, "A mix-up to watch").orElseThrow().action().kind());
        assertEquals("n5-04", card(cards, "Grammar lessons finished").orElseThrow().action().lessonId());
        assertEquals(null, cards.getLast().action(), "the closing card has no button");
    }
}
