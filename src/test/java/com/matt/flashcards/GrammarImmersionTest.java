package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class GrammarImmersionTest {

    private static GrammarImmersion immersion;
    private static List<GrammarLesson> lessons;

    @BeforeAll
    static void loadTheBundledLists() throws IOException {
        immersion = GrammarImmersion.load(ImmersionGuide.load());
        lessons = GrammarGuide.load().allLessons();
    }

    @Test
    void everyMatchPointsToARealLessonAndARealMaterial() {
        // A match whose link isn't in the Immersion list is dropped when loading, so this catches typos too.
        long lessonsWithOne = lessons.stream().filter(lesson -> immersion.forLesson(lesson.id()).isPresent()).count();

        assertEquals(9, immersion.size(), "every match in the file found its material");
        assertEquals(immersion.size(), lessonsWithOne, "every match is for a lesson that exists");
    }

    @Test
    void theTeFormLessonSuggestsASongWhoseTitleUsesIt() {
        GrammarImmersion.Suggestion suggestion = immersion.forLesson("n5-07").orElseThrow();

        assertTrue(suggestion.material().name().startsWith("上を向いて歩こう"), suggestion.material().name());
        assertTrue(suggestion.listenFor().contains("向いて"), suggestion.listenFor());
    }

    @Test
    void aVideoShownOnlyWithItsLessonCarriesItsOwnDetailsAndPicture() throws IOException {
        GrammarImmersion.Suggestion wanting = immersion.forLesson("n5-09").orElseThrow();

        assertTrue(wanting.material().name().contains("〜たいです"), wanting.material().name());
        assertTrue(wanting.listenFor().contains("〜たいです"), wanting.listenFor());
        assertTrue(ImmersionGuide.thumbnailOf(wanting.material()).toString().startsWith("https://i.ytimg.com/"));
        assertFalse(ImmersionGuide.load().contains(wanting.material()), "it isn't added to the Immersion page");
    }

    @Test
    void lessonsWithoutAClearMatchSuggestNothing() {
        assertFalse(immersion.forLesson("n5-04").isPresent(), "こそあど words");
        assertFalse(immersion.forLesson("n4-10").isPresent(), "passive and causative");
    }
}
