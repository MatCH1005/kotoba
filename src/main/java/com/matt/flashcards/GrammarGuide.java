package com.matt.flashcards;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

/**
 * The grammar guide bundled with the app: lessons grouped by JLPT level (N5, the beginner
 * level, first), free resources for learning more, and links for the levels the app doesn't
 * teach itself.
 */
record GrammarGuide(List<Level> levels, List<Link> beyond, List<Resource> resources) {

    /** A JLPT level and its lessons, such as N5, "Beginner". */
    record Level(String level, String title, String description, List<GrammarLesson> lessons) {
    }

    /** A link to a page on another site, opened in the web browser. */
    record Link(String title, String url) {
    }

    /** A free site or course for learning more, with a line about what it is. */
    record Resource(String title, String url, String description) {
    }

    /** The only sites the guide links to: free, well-known Japanese learning sites. */
    static final Set<String> TRUSTED_SITES = Set.of(
            "guidetojapanese.org", "www.tofugu.com", "jlptsensei.com", "www.nhk.or.jp", "imabi.org", "bunpro.jp");

    private static final String RESOURCE = "grammar-lessons.json";

    /** The guide bundled with the app, in the chosen language ({@link GrammarTranslation}). */
    static GrammarGuide load() throws IOException {
        try (InputStream resource = GrammarGuide.class.getResourceAsStream(RESOURCE)) {
            if (resource == null) {
                throw new IOException(Text.get("grammar.missing"));
            }
            Reader reader = new InputStreamReader(resource, StandardCharsets.UTF_8);
            JsonElement lessons = GrammarTranslation.inChosenLanguage(JsonParser.parseReader(reader));
            GrammarGuide guide = new Gson().fromJson(lessons, GrammarGuide.class);
            if (guide == null || guide.levels() == null) {
                throw new IOException(Text.get("grammar.empty"));
            }
            return guide;
        } catch (JsonParseException | IllegalStateException e) {
            throw new IOException(Text.get("grammar.damaged"), e);
        }
    }

    /** All lessons in order, across levels. */
    List<GrammarLesson> allLessons() {
        return levels.stream().flatMap(level -> level.lessons().stream()).toList();
    }

    /** Whether {@code url} is safe to open: HTTPS, on one of the {@link #TRUSTED_SITES}. */
    static boolean isTrustedLink(String url) {
        try {
            URI uri = URI.create(url);
            return "https".equals(uri.getScheme()) && TRUSTED_SITES.contains(uri.getHost());
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
