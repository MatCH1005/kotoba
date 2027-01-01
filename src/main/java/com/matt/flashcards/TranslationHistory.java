package com.matt.flashcards;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/**
 * The user's past translations, newest first, saved in a file next to their words so they can
 * look at one again without translating it again. Keeps the latest {@link #MAX_ENTRIES}.
 */
final class TranslationHistory {

    static final int MAX_ENTRIES = 20;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** One past translation and when it was made, written like "2026-10-17T14:05". */
    record Entry(String translatedAt, TranslationResult result) {
    }

    private final Path file;
    private final ObservableList<Entry> entries = FXCollections.observableArrayList();

    TranslationHistory(Path file) {
        this.file = file;
    }

    static TranslationHistory inHomeFolder() {
        return new TranslationHistory(Path.of(System.getProperty("user.home"), ".japanese-flashcards", "translations.json"));
    }

    ObservableList<Entry> entries() {
        return entries;
    }

    /** Loads the saved history; a missing file means no history yet. */
    void load() throws IOException {
        if (!Files.exists(file)) {
            entries.clear();
            return;
        }
        try {
            List<Entry> saved = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8),
                    new TypeToken<List<Entry>>() {}.getType());
            entries.setAll(saved == null ? List.of()
                    : saved.stream().filter(entry -> entry != null && entry.result() != null)
                            .limit(MAX_ENTRIES).toList());
        } catch (JsonParseException | IllegalArgumentException e) {
            throw new IOException("The translation history file is damaged: " + file, e);
        }
    }

    /**
     * Puts {@code result} at the top. An earlier translation of the same text the same way is
     * replaced, so translating something twice doesn't list it twice.
     *
     * @return false if the history couldn't be saved
     */
    boolean add(TranslationResult result, LocalDateTime when) {
        List<Entry> updated = new ArrayList<>();
        updated.add(new Entry(when.truncatedTo(ChronoUnit.MINUTES).toString(), result));
        for (Entry entry : entries) {
            boolean sameText = entry.result().source().equals(result.source())
                    && entry.result().direction() == result.direction();
            if (!sameText && updated.size() < MAX_ENTRIES) {
                updated.add(entry);
            }
        }
        entries.setAll(updated);
        return save();
    }

    /** @return false if the history couldn't be saved */
    boolean clear() {
        entries.clear();
        return save();
    }

    private boolean save() {
        try {
            Files.createDirectories(file.getParent());
            Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(temporary, GSON.toJson(List.copyOf(entries)), StandardCharsets.UTF_8);
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
