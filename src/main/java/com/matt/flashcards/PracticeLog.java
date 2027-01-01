package com.matt.flashcards;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** How many quiz questions the user answered (and got right) on each day. */
final class PracticeLog {

    /** One day's quiz practice. */
    record Day(int answered, int right) {

        static final Day NONE = new Day(0, 0);

        Day {
            if (answered < 0 || right < 0 || right > answered) {
                throw new IllegalArgumentException("Counts must be 0 or more, with right ≤ answered.");
            }
        }
    }

    /** One day with its practice. */
    record DatedDay(LocalDate date, Day day) {
    }

    private final TreeMap<LocalDate, Day> days = new TreeMap<>();

    /** Records one quiz answer on {@code date}. */
    void recordAnswer(LocalDate date, boolean right) {
        Day day = dayOn(date);
        days.put(date, new Day(day.answered() + 1, day.right() + (right ? 1 : 0)));
    }

    /** Turns one wrong answer on {@code date} into a right one, for "I knew it, count as right". */
    void countOneAsRight(LocalDate date) {
        Day day = dayOn(date);
        if (day.right() < day.answered()) {
            days.put(date, new Day(day.answered(), day.right() + 1));
        }
    }

    Day dayOn(LocalDate date) {
        return days.getOrDefault(date, Day.NONE);
    }

    /** The days from {@code from} to {@code to} (both included) with any practice, oldest first. */
    List<DatedDay> practicedBetween(LocalDate from, LocalDate to) {
        List<DatedDay> practiced = new ArrayList<>();
        days.subMap(from, true, to, true)
                .forEach((date, day) -> practiced.add(new DatedDay(date, day)));
        return practiced;
    }

    /** The log as dates written like "2026-10-13", for saving. */
    Map<String, Day> toSaved() {
        Map<String, Day> saved = new TreeMap<>();
        days.forEach((date, day) -> saved.put(date.toString(), day));
        return saved;
    }

    /** A log loaded from {@link #toSaved()}'s form; days with unreadable dates are skipped. */
    static PracticeLog fromSaved(Map<String, Day> saved) {
        PracticeLog log = new PracticeLog();
        saved.forEach((date, day) -> {
            try {
                log.days.put(LocalDate.parse(date), day);
            } catch (DateTimeParseException e) {
                // A hand-edited or damaged date shouldn't stop the app from loading.
            }
        });
        return log;
    }
}
