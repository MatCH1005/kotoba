package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class GrammarPracticeTest {

    private static List<GrammarLesson> lessons;

    @BeforeAll
    static void loadTheBundledGuide() throws IOException {
        lessons = GrammarGuide.load().allLessons();
    }

    @Test
    void drawsOnlyFromFinishedLessons() {
        Set<String> finished = Set.of("n5-02", "n5-07", "n4-03");

        List<GrammarPractice.Item> round = GrammarPractice.round(lessons,
                lesson -> finished.contains(lesson.id()), 10, new Random(1));

        assertEquals(10, round.size());
        for (GrammarPractice.Item item : round) {
            assertTrue(finished.contains(item.lesson().id()), item.lesson().id() + " isn't finished");
        }
        assertTrue(GrammarPractice.fromFinishedLessons(lessons, lesson -> finished.contains(lesson.id())));
    }

    @Test
    void drawsFromEveryLessonWhenNoneIsFinished() {
        List<GrammarPractice.Item> round = GrammarPractice.round(lessons, lesson -> false, 10, new Random(2));

        assertEquals(10, round.size());
        assertFalse(GrammarPractice.fromFinishedLessons(lessons, lesson -> false));
        Set<String> lessonsUsed = new HashSet<>(round.stream().map(item -> item.lesson().id()).toList());
        assertTrue(lessonsUsed.size() > 1, "a mix of lessons, not just one");
    }

    @Test
    void neverRepeatsAQuestionAndStopsWhenThereAreFewer() {
        // One finished lesson has 5 Check and 5 extra questions, so asking for 20 gives those 10, each once.
        List<GrammarPractice.Item> round = GrammarPractice.round(lessons,
                lesson -> lesson.id().equals("n5-01"), 20, new Random(3));

        assertEquals(10, round.size());
        assertEquals(10, new HashSet<>(round.stream().map(GrammarPractice.Item::question).toList()).size());
    }

    @Test
    void quizzesMixFamiliarAndNewQuestions() {
        List<GrammarLesson> n5 = lessons.subList(0, 10);

        List<GrammarPractice.Item> quiz = GrammarPractice.quiz(n5, 40, new Random(4));

        assertEquals(40, quiz.size());
        assertTrue(quiz.stream().anyMatch(GrammarPractice.Item::extra), "some new questions");
        assertTrue(quiz.stream().anyMatch(item -> !item.extra()), "some from the lessons' Checks");
        assertEquals(100, GrammarPractice.allQuestions(n5).size(), "N5 has 10 lessons of 10 questions");
    }
}
