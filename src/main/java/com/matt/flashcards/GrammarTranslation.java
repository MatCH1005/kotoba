package com.matt.flashcards;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * The grammar lessons' English in Traditional Chinese, from {@code grammar_zh_TW.json}: each
 * English sentence paired with its Chinese. The lessons are written once, in English; when Chinese
 * is chosen, each English sentence found here is swapped for its Chinese as the lessons load.
 * Japanese, readings, and links are never in the file, so they stay as they are, and a sentence
 * not translated yet stays English.
 */
final class GrammarTranslation {

    static final String RESOURCE = "grammar_zh_TW.json";

    private GrammarTranslation() {
    }

    /** The English-to-Chinese pairs; empty if the file is missing or damaged, so lessons show in English. */
    static Map<String, String> pairs() {
        try (InputStream resource = GrammarTranslation.class.getResourceAsStream(RESOURCE)) {
            if (resource == null) {
                return Map.of();
            }
            Map<String, String> pairs = new Gson().fromJson(new InputStreamReader(resource, StandardCharsets.UTF_8),
                    new TypeToken<Map<String, String>>() {}.getType());
            return pairs == null ? Map.of() : pairs;
        } catch (IOException | JsonParseException e) {
            return Map.of();
        }
    }

    /** {@code english}, the lessons as read from their file, in the chosen language. */
    static JsonElement inChosenLanguage(JsonElement english) {
        if (Text.language() != Language.TRADITIONAL_CHINESE) {
            return english;
        }
        return translated(english, pairs());
    }

    /** A copy of {@code tree} with every string found in {@code pairs} swapped for its translation. */
    static JsonElement translated(JsonElement tree, Map<String, String> pairs) {
        if (tree.isJsonPrimitive() && tree.getAsJsonPrimitive().isString()) {
            String translation = pairs.get(tree.getAsString());
            return translation == null ? tree : new JsonPrimitive(translation);
        }
        if (tree.isJsonArray()) {
            JsonArray copy = new JsonArray();
            tree.getAsJsonArray().forEach(item -> copy.add(translated(item, pairs)));
            return copy;
        }
        if (tree.isJsonObject()) {
            JsonObject copy = new JsonObject();
            tree.getAsJsonObject().entrySet().forEach(entry -> copy.add(entry.getKey(), translated(entry.getValue(), pairs)));
            return copy;
        }
        return tree;
    }
}
