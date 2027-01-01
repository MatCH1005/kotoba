package com.matt.flashcards;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Which grammar lessons the user has finished, saved next to their words. */
final class GrammarProgress {

    private final Path file;
    private final Set<String> finished = new TreeSet<>();

    GrammarProgress(Path file) {
        this.file = file;
    }

    static GrammarProgress inHomeFolder() {
        return new GrammarProgress(Path.of(System.getProperty("user.home"), ".japanese-flashcards", "grammar.json"));
    }

    /** Loads the finished lessons; a missing file means none yet. */
    void load() throws IOException {
        finished.clear();
        if (!Files.exists(file)) {
            return;
        }
        try {
            List<String> saved = new Gson().fromJson(Files.readString(file, StandardCharsets.UTF_8),
                    new TypeToken<List<String>>() {}.getType());
            if (saved != null) {
                finished.addAll(saved);
            }
        } catch (JsonParseException e) {
            throw new IOException("The grammar progress file is damaged: " + file, e);
        }
    }

    boolean isFinished(GrammarLesson lesson) {
        return finished.contains(lesson.id());
    }

    /**
     * Marks {@code lesson} as finished and saves.
     *
     * @return false if it couldn't be saved
     */
    boolean markFinished(GrammarLesson lesson) {
        finished.add(lesson.id());
        try {
            Files.createDirectories(file.getParent());
            Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(temporary, new Gson().toJson(List.copyOf(finished)), StandardCharsets.UTF_8);
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
