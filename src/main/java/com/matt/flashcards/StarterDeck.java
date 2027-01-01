package com.matt.flashcards;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * A ready-made deck of words bundled with the app, such as "Beginner essentials", that the user
 * can add from the Decks page instead of typing every word in. Bundled in
 * {@code starter-decks.json}.
 */
record StarterDeck(String name, String description, List<Word> words) {

    /** One word: as written, its kana reading ("" when it's written in kana already), and its meaning. */
    record Word(String word, String reading, String meaning) {

        Word {
            reading = reading == null ? "" : reading;
        }
    }

    private static final String RESOURCE = "starter-decks.json";

    /** The starter decks bundled with the app. */
    static List<StarterDeck> loadAll() throws IOException {
        try (InputStream resource = StarterDeck.class.getResourceAsStream(RESOURCE)) {
            if (resource == null) {
                throw new IOException(Text.get("starter.missing"));
            }
            List<StarterDeck> decks = new Gson().fromJson(new InputStreamReader(resource, StandardCharsets.UTF_8),
                    new TypeToken<List<StarterDeck>>() {}.getType());
            return decks == null ? List.of() : List.copyOf(decks);
        } catch (JsonParseException e) {
            throw new IOException(Text.get("starter.damaged"), e);
        }
    }
}
