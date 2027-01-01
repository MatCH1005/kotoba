package com.matt.flashcards;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Immersion matched to grammar lessons: for a lesson whose grammar clearly shows up in one of the
 * hand-picked materials (such as 上を向いて歩こう for the て form), that material and what to
 * listen for. Only some lessons have one; the matches are in {@code grammar-immersion.json}.
 */
final class GrammarImmersion {

    private static final String RESOURCE = "grammar-immersion.json";

    /** A lesson's suggestion: the material, and what in it uses the lesson's grammar. */
    record Suggestion(ImmersionGuide.Material material, String listenFor) {
    }

    /**
     * One line of the matches file: a lesson's id, a material's link, and what to listen for. A
     * link that isn't on the Immersion page (one video, shown only with its lesson) also gives the
     * video's {@code video} details: its name, kind, level, description, and picture.
     */
    private record Match(String lesson, String url, String listenFor, ImmersionGuide.Material video) {
    }

    private final Map<String, Suggestion> byLesson;

    private GrammarImmersion(Map<String, Suggestion> byLesson) {
        this.byLesson = Map.copyOf(byLesson);
    }

    /**
     * The matches bundled with the app, each joined to its material in {@code materials} by its
     * link, or to the single video it describes itself.
     */
    static GrammarImmersion load(List<ImmersionGuide.Material> materials) throws IOException {
        try (InputStream resource = GrammarImmersion.class.getResourceAsStream(RESOURCE)) {
            if (resource == null) {
                throw new IOException(Text.get("grammarImmersion.missing"));
            }
            Reader reader = new InputStreamReader(resource, StandardCharsets.UTF_8);
            // What to listen for is written like the lessons, so it is translated the same way.
            JsonElement list = GrammarTranslation.inChosenLanguage(JsonParser.parseReader(reader));
            List<Match> matches = new Gson().fromJson(list, new TypeToken<List<Match>>() {}.getType());
            Map<String, Suggestion> byLesson = new HashMap<>();
            for (Match match : matches == null ? List.<Match>of() : matches) {
                materials.stream()
                        .filter(material -> material.url().equals(match.url()))
                        .findFirst()
                        .or(() -> Optional.ofNullable(match.video()).filter(video -> video.url().equals(match.url())))
                        .ifPresent(material -> byLesson.put(match.lesson(), new Suggestion(material, match.listenFor())));
            }
            return new GrammarImmersion(byLesson);
        } catch (JsonParseException | IllegalStateException e) {
            throw new IOException(Text.get("grammarImmersion.damaged"), e);
        }
    }

    /** No suggestions at all, for when the lists couldn't be loaded. */
    static GrammarImmersion none() {
        return new GrammarImmersion(Map.of());
    }

    /** The suggestion for the lesson with {@code lessonId}, if it has one. */
    Optional<Suggestion> forLesson(String lessonId) {
        return Optional.ofNullable(byLesson.get(lessonId));
    }

    /** How many lessons have a suggestion. */
    int size() {
        return byLesson.size();
    }
}
