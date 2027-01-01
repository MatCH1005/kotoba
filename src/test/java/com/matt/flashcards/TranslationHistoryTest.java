package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TranslationHistoryTest {

    private static final LocalDateTime NOON = LocalDateTime.of(2026, 10, 17, 12, 0, 30);

    @TempDir
    Path folder;

    private static TranslationResult translated(String source, String translation) {
        return TranslationResult.basic(source, TranslationDirection.ENGLISH_TO_JAPANESE, translation,
                TranslationResult.Engine.MYMEMORY);
    }

    @Test
    void keepsTranslationsNewestFirstAcrossARestart() throws Exception {
        Path file = folder.resolve("translations.json");
        TranslationHistory history = new TranslationHistory(file);
        assertTrue(history.add(translated("cat", "猫"), NOON));
        assertTrue(history.add(translated("dog", "犬"), NOON.plusMinutes(1)));

        TranslationHistory afterRestart = new TranslationHistory(file);
        afterRestart.load();

        assertEquals(List.of("dog", "cat"),
                afterRestart.entries().stream().map(entry -> entry.result().source()).toList());
        assertEquals("2026-10-17T12:01", afterRestart.entries().getFirst().translatedAt());
    }

    @Test
    void translatingTheSameTextAgainMovesItToTheTopInsteadOfListingItTwice() {
        TranslationHistory history = new TranslationHistory(folder.resolve("translations.json"));
        history.add(translated("cat", "猫"), NOON);
        history.add(translated("dog", "犬"), NOON);

        history.add(translated("cat", "ネコ"), NOON);

        assertEquals(List.of("ネコ", "犬"),
                history.entries().stream().map(entry -> entry.result().translation()).toList());
    }

    @Test
    void keepsOnlyTheLatestEntries() {
        TranslationHistory history = new TranslationHistory(folder.resolve("translations.json"));
        for (int i = 0; i < TranslationHistory.MAX_ENTRIES + 5; i++) {
            history.add(translated("word " + i, "言葉"), NOON);
        }

        assertEquals(TranslationHistory.MAX_ENTRIES, history.entries().size());
        assertEquals("word " + (TranslationHistory.MAX_ENTRIES + 4), history.entries().getFirst().result().source());
    }

    @Test
    void clearingEmptiesTheSavedHistory() throws Exception {
        Path file = folder.resolve("translations.json");
        TranslationHistory history = new TranslationHistory(file);
        history.add(translated("cat", "猫"), NOON);

        history.clear();
        TranslationHistory afterRestart = new TranslationHistory(file);
        afterRestart.load();

        assertTrue(afterRestart.entries().isEmpty());
    }

    @Test
    void aLongerHistorySavedBeforeTheLimitIsTrimmedWhenLoaded() throws Exception {
        Path file = folder.resolve("translations.json");
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < 30; i++) {
            json.append(i == 0 ? "" : ",").append("{\"translatedAt\":\"2026-10-17T12:00\",\"result\":{\"source\":\"word ")
                    .append(i).append("\",\"direction\":\"ENGLISH_TO_JAPANESE\",\"translation\":\"言葉\",\"engine\":\"MYMEMORY\"}}");
        }
        Files.writeString(file, json.append("]"));
        TranslationHistory history = new TranslationHistory(file);

        history.load();

        assertEquals(TranslationHistory.MAX_ENTRIES, history.entries().size());
        assertEquals("word 0", history.entries().getFirst().result().source(), "the newest are kept");
    }
}
