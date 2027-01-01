package com.matt.flashcards;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.TreeMap;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.SimpleIntegerProperty;

/**
 * Small choices the app remembers between runs, such as how tall the user dragged the Translate
 * box or which color theme they chose, saved in {@code settings.json} next to their words. A
 * missing or damaged file just means the defaults.
 */
final class AppSettings {

    private static final String WELCOME_SEEN = "welcomeSeen";
    /** Where dark mode was remembered before there were themes; read only to carry it over. */
    private static final String DARK_MODE = "darkMode";
    private static final String THEME = "theme";
    private static final String LANGUAGE = "language";

    private static final String WORDS_TO_WORK_ON = "wordsToWorkOn";
    private static final String DAILY_GOAL = "dailyGoal";

    private final Path file;
    private final Map<String, Double> numbers = new TreeMap<>();
    private final IntegerProperty wordsToWorkOn = new SimpleIntegerProperty();
    private final IntegerProperty dailyGoal = new SimpleIntegerProperty();

    AppSettings(Path file) {
        this.file = file;
        load();
        wordsToWorkOn.set(validWordsToWorkOn((int) number(WORDS_TO_WORK_ON, StudyBatch.DEFAULT_SIZE)));
        dailyGoal.set(Math.clamp((int) number(DAILY_GOAL, DailyGoal.DEFAULT), DailyGoal.SMALLEST, DailyGoal.LARGEST));
    }

    static AppSettings inHomeFolder() {
        return new AppSettings(Path.of(System.getProperty("user.home"), ".japanese-flashcards", "settings.json"));
    }

    private void load() {
        if (!Files.exists(file)) {
            return;
        }
        try {
            Map<String, Double> saved = new Gson().fromJson(Files.readString(file, StandardCharsets.UTF_8),
                    new TypeToken<Map<String, Double>>() {}.getType());
            if (saved != null) {
                numbers.putAll(saved);
            }
        } catch (IOException | JsonParseException e) {
            // Settings are only conveniences; fall back to the defaults rather than failing.
            numbers.clear();
        }
    }

    /** The saved number for {@code key}, or {@code fallback} if none is saved. */
    double number(String key, double fallback) {
        Double saved = numbers.get(key);
        return saved == null || saved.isNaN() ? fallback : saved;
    }

    /**
     * Saves {@code value} for {@code key}.
     *
     * @return false if it couldn't be saved
     */
    boolean setNumber(String key, double value) {
        numbers.put(key, value);
        try {
            Files.createDirectories(file.getParent());
            Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(temporary, new Gson().toJson(numbers), StandardCharsets.UTF_8);
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /** Whether this is the first time the app runs, so it should open on the welcome. */
    boolean isFirstRun() {
        return number(WELCOME_SEEN, 0) == 0;
    }

    /** Remembers that the welcome was shown, so the app opens on Home from now on. */
    void markWelcomeSeen() {
        setNumber(WELCOME_SEEN, 1);
    }

    /** Every saved number whose key starts with {@code prefix}, keyed by the rest of the key. */
    Map<String, Double> numbersStartingWith(String prefix) {
        Map<String, Double> found = new TreeMap<>();
        numbers.forEach((key, value) -> {
            if (key.startsWith(prefix)) {
                found.put(key.substring(prefix.length()), value);
            }
        });
        return found;
    }

    /** Whether something has happened (or been chosen), such as opening the Kana page; false until set. */
    boolean flag(String key) {
        return number(key, 0) == 1;
    }

    /**
     * Remembers {@code key} as on or off.
     *
     * @return false if it couldn't be saved
     */
    boolean setFlag(String key, boolean on) {
        return setNumber(key, on ? 1 : 0);
    }

    /**
     * The color theme chosen on the Settings page; Light by default. Someone who chose dark mode
     * before there were themes gets Dark.
     */
    Theme theme() {
        int saved = (int) number(THEME, -1);
        if (saved >= 0 && saved < Theme.values().length) {
            return Theme.values()[saved];
        }
        return number(DARK_MODE, 0) == 1 ? Theme.DARK : Theme.LIGHT;
    }

    /**
     * Remembers the user's theme for the next time the app opens.
     *
     * @return false if it couldn't be saved
     */
    boolean setTheme(Theme theme) {
        return setNumber(THEME, theme.ordinal());
    }

    /** The language of the app's text, chosen on the Settings page; English by default. */
    Language language() {
        int saved = (int) number(LANGUAGE, 0);
        return saved >= 0 && saved < Language.values().length ? Language.values()[saved] : Language.ENGLISH;
    }

    /**
     * Remembers the user's language for the next time the app opens.
     *
     * @return false if it couldn't be saved
     */
    boolean setLanguage(Language language) {
        return setNumber(LANGUAGE, language.ordinal());
    }

    /**
     * How many words each deck has to work on (see {@link StudyBatch}), chosen on the Settings
     * page. Pages that show the number listen to this, so they update as soon as it changes.
     */
    ReadOnlyIntegerProperty wordsToWorkOnProperty() {
        return wordsToWorkOn;
    }

    int wordsToWorkOn() {
        return wordsToWorkOn.get();
    }

    /**
     * Changes how many words each deck has to work on, kept within the allowed range.
     *
     * @return false if it couldn't be saved
     */
    boolean setWordsToWorkOn(int count) {
        wordsToWorkOn.set(validWordsToWorkOn(count));
        return setNumber(WORDS_TO_WORK_ON, wordsToWorkOn.get());
    }

    private static int validWordsToWorkOn(int count) {
        return Math.clamp(count, StudyBatch.SMALLEST, StudyBatch.LARGEST);
    }

    /** How many quiz questions to answer each day ({@link DailyGoal}); Home listens to it. */
    ReadOnlyIntegerProperty dailyGoalProperty() {
        return dailyGoal;
    }

    int dailyGoal() {
        return dailyGoal.get();
    }

    /**
     * Changes the daily goal, kept within the allowed range.
     *
     * @return false if it couldn't be saved
     */
    boolean setDailyGoal(int questions) {
        dailyGoal.set(Math.clamp(questions, DailyGoal.SMALLEST, DailyGoal.LARGEST));
        return setNumber(DAILY_GOAL, dailyGoal.get());
    }
}
