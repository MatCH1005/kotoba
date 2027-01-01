package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PracticeLogTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 10, 12);

    @Test
    void countsAnswersAndRightAnswersPerDay() {
        PracticeLog log = new PracticeLog();
        log.recordAnswer(MONDAY, true);
        log.recordAnswer(MONDAY, false);
        log.recordAnswer(MONDAY.plusDays(1), true);

        assertEquals(new PracticeLog.Day(2, 1), log.dayOn(MONDAY));
        assertEquals(new PracticeLog.Day(1, 1), log.dayOn(MONDAY.plusDays(1)));
        assertEquals(PracticeLog.Day.NONE, log.dayOn(MONDAY.minusDays(1)));
    }

    @Test
    void countingAWrongAnswerAsRightFixesThatDaysRightCount() {
        PracticeLog log = new PracticeLog();
        log.recordAnswer(MONDAY, false);
        log.countOneAsRight(MONDAY);
        log.countOneAsRight(MONDAY);

        assertEquals(new PracticeLog.Day(1, 1), log.dayOn(MONDAY), "can't be right more than answered");
    }

    @Test
    void practicedDaysInARangeIncludeBothEndsOldestFirst() {
        PracticeLog log = new PracticeLog();
        log.recordAnswer(MONDAY.minusDays(1), true);
        log.recordAnswer(MONDAY, true);
        log.recordAnswer(MONDAY.plusDays(2), false);
        log.recordAnswer(MONDAY.plusDays(5), true);

        assertEquals(List.of(
                new PracticeLog.DatedDay(MONDAY, new PracticeLog.Day(1, 1)),
                new PracticeLog.DatedDay(MONDAY.plusDays(2), new PracticeLog.Day(1, 0))),
                log.practicedBetween(MONDAY, MONDAY.plusDays(2)), "days without practice are left out");
    }

    @Test
    void survivesSavingAndLoadingAndSkipsDamagedDates() {
        PracticeLog log = new PracticeLog();
        log.recordAnswer(MONDAY, true);
        Map<String, PracticeLog.Day> saved = new HashMap<>(log.toSaved());
        saved.put("not a date", new PracticeLog.Day(5, 5));

        PracticeLog loaded = PracticeLog.fromSaved(saved);

        assertEquals(Map.of("2026-10-12", new PracticeLog.Day(1, 1)), loaded.toSaved());
    }
}
