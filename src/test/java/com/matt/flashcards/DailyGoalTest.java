package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DailyGoalTest {

    @Test
    void showsHowFarAlongTodayIs() {
        assertEquals("Today: 0 / 20 questions", DailyGoal.progressText(0, 20));
        assertEquals("Today: 12 / 20 questions", DailyGoal.progressText(12, 20));
        assertEquals(0.6, DailyGoal.fraction(12, 20), 1e-9);
    }

    @Test
    void reachingTheGoalShowsItDoneWithTodaysCount() {
        assertFalse(DailyGoal.isMet(19, 20));
        assertTrue(DailyGoal.isMet(20, 20));
        assertEquals("Today's goal done ✓  ·  23 questions", DailyGoal.progressText(23, 20));
        assertEquals(1.0, DailyGoal.fraction(23, 20), 1e-9, "the bar doesn't go past full");
    }
}
