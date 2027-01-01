package com.matt.flashcards;

/**
 * A gentle daily target: how many quiz questions (word or grammar, right or wrong) to answer each
 * day, set on the Settings page and shown on Home. No streaks or timers; it starts again each day.
 */
final class DailyGoal {

    static final int DEFAULT = 20;
    static final int STEP = 10;
    static final int SMALLEST = 10;
    static final int LARGEST = 200;

    private DailyGoal() {
    }

    static boolean isMet(int answeredToday, int goal) {
        return answeredToday >= goal;
    }

    /** Home's line, such as "Today: 12 / 20 questions", or "Today's goal done ✓ · 23 questions". */
    static String progressText(int answeredToday, int goal) {
        if (isMet(answeredToday, goal)) {
            return Text.get("goal.done", Text.count("count.questions", answeredToday));
        }
        return Text.get("goal.progress", answeredToday, Text.count("count.questions", goal));
    }

    /** How far along today is, from 0 to 1, for the bar beside the line. */
    static double fraction(int answeredToday, int goal) {
        return Math.min(1.0, (double) answeredToday / goal);
    }
}
