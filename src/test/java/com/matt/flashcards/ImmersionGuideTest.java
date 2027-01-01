package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ImmersionGuideTest {

    private static List<ImmersionGuide.Material> materials;

    @BeforeAll
    static void loadTheBundledList() throws IOException {
        materials = ImmersionGuide.load();
    }

    @Test
    void everyMaterialIsCompleteAndOpensASecureLink() {
        assertTrue(materials.size() >= 10, materials.size() + " materials");
        for (ImmersionGuide.Material material : materials) {
            assertNotNull(material.type(), material.name());
            assertNotNull(material.level(), material.name());
            assertFalse(material.description().isBlank(), material.name());
            assertTrue(material.url().startsWith("https://"), material.url());
        }
        assertEquals(materials.size(), new HashSet<>(materials.stream().map(ImmersionGuide.Material::url).toList()).size(),
                "no link twice");
    }

    @Test
    void everyMaterialHasItsOwnBundledPicture() {
        for (ImmersionGuide.Material material : materials) {
            assertNotNull(ImmersionGuide.thumbnailOf(material), material.name() + " has no picture in the app");
        }
        assertEquals(materials.size(),
                new HashSet<>(materials.stream().map(ImmersionGuide.Material::thumbnail).toList()).size(),
                "no picture used twice");
    }

    @Test
    void thereIsSomethingOfEveryKindForBeginners() {
        for (ImmersionGuide.Type type : ImmersionGuide.Type.values()) {
            assertFalse(ImmersionGuide.filter(materials, type, ImmersionGuide.Level.BEGINNER).isEmpty(), type.toString());
        }
    }

    @Test
    void filteringByKindAndLevelKeepsOnlyThoseThatMatch() {
        List<ImmersionGuide.Material> easyReading =
                ImmersionGuide.filter(materials, ImmersionGuide.Type.READING, ImmersionGuide.Level.EASY);

        assertFalse(easyReading.isEmpty());
        assertTrue(easyReading.stream().allMatch(material -> material.type() == ImmersionGuide.Type.READING
                && material.level() == ImmersionGuide.Level.EASY));
        assertEquals(materials, ImmersionGuide.filter(materials, null, null));
    }

    @Test
    void homePicksOneOfEachKindAtTheLevelAndChangesDaily() {
        LocalDate today = LocalDate.of(2026, 10, 30);
        List<ImmersionGuide.Material> picks = ImmersionGuide.picksFor(materials, ImmersionGuide.Level.BEGINNER, today);

        assertEquals(List.of(ImmersionGuide.Type.READING, ImmersionGuide.Type.LISTENING, ImmersionGuide.Type.WATCHING,
                ImmersionGuide.Type.SONGS), picks.stream().map(ImmersionGuide.Material::type).toList());
        assertTrue(picks.stream().allMatch(material -> material.level() == ImmersionGuide.Level.BEGINNER));
        assertNotEquals(picks, ImmersionGuide.picksFor(materials, ImmersionGuide.Level.BEGINNER, today.plusDays(1)),
                "a different pick tomorrow");
    }

    @Test
    void aKindWithNothingAtTheLevelFallsBackToAnEasierOne() {
        // There is no Intermediate listening, so an Intermediate learner gets an easier podcast.
        List<ImmersionGuide.Material> picks =
                ImmersionGuide.picksFor(materials, ImmersionGuide.Level.INTERMEDIATE, LocalDate.of(2026, 10, 30));

        assertEquals(4, picks.size());
        assertEquals(ImmersionGuide.Type.LISTENING, picks.get(1).type());
    }

    @Test
    void songsComeAtEveryLevelAndSayHowHardTheirLyricsAre() {
        for (ImmersionGuide.Level level : ImmersionGuide.Level.values()) {
            List<ImmersionGuide.Material> songs = ImmersionGuide.filter(materials, ImmersionGuide.Type.SONGS, level);
            assertFalse(songs.isEmpty(), level.toString());
            assertEquals("Songs · Lyrics: " + level, ImmersionGuide.kindAndLevel(songs.getFirst(), LocalDate.now()));
        }
    }

    @Test
    void everySongOpensItsOwnVideoRatherThanASearch() {
        for (ImmersionGuide.Material song : ImmersionGuide.filter(materials, ImmersionGuide.Type.SONGS, null)) {
            assertTrue(song.url().startsWith("https://www.youtube.com/watch?v="), song.name() + ": " + song.url());
        }
    }

    @Test
    void otherKindsShowTheirLevelPlainly() {
        ImmersionGuide.Material reading =
                ImmersionGuide.filter(materials, ImmersionGuide.Type.READING, ImmersionGuide.Level.EASY).getFirst();

        assertEquals("Reading · Easy", ImmersionGuide.kindAndLevel(reading, LocalDate.now()));
    }

    @Test
    void theSuggestedLevelGoesUpOnceEnoughWordsAreMastered() {
        assertEquals(ImmersionGuide.Level.BEGINNER, ImmersionGuide.levelFor(0));
        assertEquals(ImmersionGuide.Level.EASY, ImmersionGuide.levelFor(ImmersionGuide.MASTERED_FOR_EASY));
    }

    @Test
    void sourcesWithAFeedAreSecureAndEveryKindButSongsHasOne() {
        List<ImmersionGuide.Material> sources = materials.stream().filter(material -> material.feed() != null).toList();

        assertTrue(sources.size() >= 5, sources.size() + " sources with a feed");
        for (ImmersionGuide.Material source : sources) {
            assertTrue(source.feed().startsWith("https://"), source.feed());
            assertFalse(source.isNew(), source.name() + " is hand-picked");
        }
        assertTrue(sources.stream().anyMatch(source -> source.type() == ImmersionGuide.Type.WATCHING));
        assertTrue(sources.stream().anyMatch(source -> source.type() == ImmersionGuide.Type.LISTENING));
    }

    @Test
    void aNewItemSaysSoAndHowLongAgoItCameOut() {
        ImmersionGuide.Material video = new ImmersionGuide.Material("Shopping in Tokyo", ImmersionGuide.Type.WATCHING,
                ImmersionGuide.Level.EASY, "New from Japanese with Shun.", "https://www.youtube.com/watch?v=abc",
                null, null, "2026-10-29", null);

        assertEquals("Watching · Easy · New, 3 days ago",
                ImmersionGuide.kindAndLevel(video, LocalDate.of(2026, 11, 1)));
        assertTrue(ImmersionGuide.Show.NEW.includes(video));
        assertFalse(ImmersionGuide.Show.HAND_PICKED.includes(video));
        assertTrue(ImmersionGuide.Show.HAND_PICKED.includes(materials.getFirst()));
        assertTrue(ImmersionGuide.Show.ALL.includes(video));
    }

    @Test
    void agesReadNaturally() {
        LocalDate today = LocalDate.of(2026, 11, 1);

        assertEquals("today", ImmersionGuide.age(today, today));
        assertEquals("yesterday", ImmersionGuide.age(today.minusDays(1), today));
        assertEquals("13 days ago", ImmersionGuide.age(today.minusDays(13), today));
        assertEquals("2 weeks ago", ImmersionGuide.age(today.minusDays(14), today));
        assertEquals("3 months ago", ImmersionGuide.age(today.minusDays(95), today));
    }
}
