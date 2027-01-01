package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AppSettingsTest {

    @TempDir
    Path folder;

    @Test
    void aSavedNumberIsRememberedAfterARestart() {
        Path file = folder.resolve("settings.json");
        assertTrue(new AppSettings(file).setNumber("translateBoxHeight", 320));

        assertEquals(320, new AppSettings(file).number("translateBoxHeight", 150));
    }

    @Test
    void withoutASavedNumberTheDefaultIsUsed() {
        assertEquals(150, new AppSettings(folder.resolve("settings.json")).number("translateBoxHeight", 150));
    }

    @Test
    void aDamagedFileFallsBackToTheDefaults() throws IOException {
        Path file = folder.resolve("settings.json");
        Files.writeString(file, "this is not json {");

        assertEquals(150, new AppSettings(file).number("translateBoxHeight", 150));
    }

    @Test
    void theThemeIsRememberedAfterARestartAndLightIsTheDefault() {
        Path file = folder.resolve("settings.json");
        assertEquals(Theme.LIGHT, new AppSettings(file).theme(), "a new user starts in Light");

        assertTrue(new AppSettings(file).setTheme(Theme.SAKURA));
        assertEquals(Theme.SAKURA, new AppSettings(file).theme(), "still Sakura after a restart");

        new AppSettings(file).setTheme(Theme.LIGHT);
        assertEquals(Theme.LIGHT, new AppSettings(file).theme(), "switching back to Light is remembered too");
    }

    @Test
    void someoneWhoChoseDarkModeBeforeThemesKeepsDark() {
        Path file = folder.resolve("settings.json");
        new AppSettings(file).setNumber("darkMode", 1);

        assertEquals(Theme.DARK, new AppSettings(file).theme());
    }

    @Test
    void everyThemeButLightHasItsColorsBundled() {
        for (Theme theme : Theme.values()) {
            if (theme != Theme.LIGHT) {
                assertTrue(Theme.class.getResource(theme.styleSheet()) != null, theme + " colors are missing");
            }
        }
    }

    @Test
    void theWelcomeOpensOnlyOnTheFirstRun() {
        Path file = folder.resolve("settings.json");
        assertTrue(new AppSettings(file).isFirstRun());

        new AppSettings(file).markWelcomeSeen();

        assertFalse(new AppSettings(file).isFirstRun(), "after a restart it opens on Home");
    }

    @Test
    void wordsToWorkOnStartsAtTwentyAndIsRememberedWithinItsRange() {
        Path file = folder.resolve("settings.json");
        AppSettings settings = new AppSettings(file);
        assertEquals(20, settings.wordsToWorkOn());

        settings.setWordsToWorkOn(30);
        assertEquals(30, new AppSettings(file).wordsToWorkOn());

        settings.setWordsToWorkOn(500);
        assertEquals(100, settings.wordsToWorkOn());
        settings.setWordsToWorkOn(0);
        assertEquals(10, settings.wordsToWorkOn());
    }

    @Test
    void theDailyGoalStartsAt20IsRememberedAndStaysInRange() {
        Path file = folder.resolve("settings.json");
        assertEquals(DailyGoal.DEFAULT, new AppSettings(file).dailyGoal());

        assertTrue(new AppSettings(file).setDailyGoal(30));
        assertEquals(30, new AppSettings(file).dailyGoal(), "still 30 after a restart");

        AppSettings settings = new AppSettings(file);
        settings.setDailyGoal(0);
        assertEquals(DailyGoal.SMALLEST, settings.dailyGoal());
        settings.setDailyGoal(5000);
        assertEquals(DailyGoal.LARGEST, settings.dailyGoal());
    }
}
