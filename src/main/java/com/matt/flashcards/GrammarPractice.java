package com.matt.flashcards;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.Predicate;

/**
 * Rounds of grammar questions mixed from several lessons, for the Grammar page's Practice and
 * the Quiz page's grammar quiz. Each lesson contributes its Check questions (familiar from the
 * lesson) and its extra questions (new ones that only appear here). Practicing never changes
 * which lessons are finished.
 */
final class GrammarPractice {

    /** How many questions a Practice round has, if there are enough. */
    static final int QUESTIONS_PER_ROUND = 10;

    /**
     * One question and the lesson it comes from.
     *
     * @param extra true for a question that isn't in the lesson's Check, so it's new to the user
     */
    record Item(GrammarLesson lesson, GrammarLesson.Question question, boolean extra) {
    }

    private GrammarPractice() {
    }

    /** Every question in {@code lessons}, the Check questions and the extra ones. */
    static List<Item> allQuestions(List<GrammarLesson> lessons) {
        List<Item> all = new ArrayList<>();
        for (GrammarLesson lesson : lessons) {
            lesson.questions().forEach(question -> all.add(new Item(lesson, question, false)));
            lesson.extraQuestions().forEach(question -> all.add(new Item(lesson, question, true)));
        }
        return all;
    }

    /** Up to {@code count} different questions from {@code lessons}, in random order. */
    static List<Item> quiz(List<GrammarLesson> lessons, int count, Random random) {
        List<Item> pool = allQuestions(lessons);
        Collections.shuffle(pool, random);
        return List.copyOf(pool.subList(0, Math.clamp(count, 0, pool.size())));
    }

    /**
     * A Practice round: up to {@code count} different questions from the finished lessons, or
     * from every lesson if none is finished.
     */
    static List<Item> round(List<GrammarLesson> lessons, Predicate<GrammarLesson> finished, int count, Random random) {
        List<GrammarLesson> from = lessons.stream().filter(finished).toList();
        return quiz(from.isEmpty() ? lessons : from, count, random);
    }

    /** Whether a round would draw only from finished lessons (false: from all, since none are finished). */
    static boolean fromFinishedLessons(List<GrammarLesson> lessons, Predicate<GrammarLesson> finished) {
        return lessons.stream().anyMatch(finished);
    }
}
