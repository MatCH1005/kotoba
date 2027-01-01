package com.matt.flashcards.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.GZIPOutputStream;

/**
 * Builds the app's dictionary from the JMdict (English) and KRADFILE JSON files published by
 * github.com/scriptin/jmdict-simplified. JMdict and KRADFILE are by the Electronic Dictionary
 * Research and Development Group (EDRDG) and licensed under CC BY-SA 4.0.
 *
 * <p>The output is a gzipped, tab-separated file with two kinds of lines:
 *
 * <pre>
 * W  written  reading  part-of-speech  common (1 or 0)  meaning     (one per word)
 * K  kanji    parts separated by spaces                             (one per kanji used)
 * </pre>
 *
 * <p>The full JMdict is over 100 MB, so words are read one at a time rather than all at once.
 */
public final class BuildDictionary {

    /** Most English glosses kept per word, so meanings stay short enough to show in a list. */
    private static final int MAX_GLOSSES = 3;

    private BuildDictionary() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 3) {
            System.err.println("Usage: BuildDictionary <jmdict.json> <kradfile.json> <output.tsv.gz>");
            System.exit(1);
        }
        JsonObject kanjiParts;
        try (Reader reader = Files.newBufferedReader(Path.of(args[1]), StandardCharsets.UTF_8)) {
            kanjiParts = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("kanji");
        }

        Path output = Path.of(args[2]);
        Files.createDirectories(output.getParent());
        Set<String> kanjiUsed = new TreeSet<>();
        int wordCount = 0;
        int commonCount = 0;
        try (Reader input = Files.newBufferedReader(Path.of(args[0]), StandardCharsets.UTF_8);
                JsonReader json = new JsonReader(input);
                OutputStream file = Files.newOutputStream(output);
                Writer writer = new OutputStreamWriter(new GZIPOutputStream(file), StandardCharsets.UTF_8)) {
            json.beginObject();
            while (json.hasNext()) {
                if (!json.nextName().equals("words")) {
                    json.skipValue();
                    continue;
                }
                json.beginArray();
                while (json.hasNext()) {
                    String[] fields = wordFields(JsonParser.parseReader(json).getAsJsonObject());
                    if (fields == null) {
                        continue;
                    }
                    writer.write("W\t" + String.join("\t", fields) + "\n");
                    wordCount++;
                    if (fields[3].equals("1")) {
                        commonCount++;
                    }
                    fields[0].codePoints()
                            .filter(BuildDictionary::isKanji)
                            .forEach(codePoint -> kanjiUsed.add(Character.toString(codePoint)));
                }
                json.endArray();
            }
            json.endObject();

            for (String kanji : kanjiUsed) {
                JsonArray parts = kanjiParts.getAsJsonArray(kanji);
                if (parts != null) {
                    List<String> partList = new ArrayList<>();
                    parts.forEach(part -> partList.add(part.getAsString()));
                    writer.write("K\t" + kanji + "\t" + String.join(" ", partList) + "\n");
                }
            }
        }
        System.out.println("Wrote " + wordCount + " words (" + commonCount + " common) and "
                + kanjiUsed.size() + " kanji to " + output + " (" + Files.size(output) / 1024 + " KB)");
    }

    /**
     * The fields of one "W" line (written, reading, part of speech, common, meaning), or null if
     * the word has no usable English meaning.
     */
    private static String[] wordFields(JsonObject word) {
        JsonArray kanjiForms = word.getAsJsonArray("kanji");
        JsonArray kanaForms = word.getAsJsonArray("kana");
        JsonArray senses = word.getAsJsonArray("sense");
        if (kanaForms.isEmpty() || senses.isEmpty()) {
            return null;
        }
        JsonObject firstSense = senses.get(0).getAsJsonObject();
        JsonArray glosses = firstSense.getAsJsonArray("gloss");
        if (glosses.isEmpty()) {
            return null;
        }
        String reading = preferredText(kanaForms);
        // Words marked "usually written using kana alone" are shown in kana, like learners see them.
        boolean usuallyKana = contains(firstSense.getAsJsonArray("misc"), "uk");
        String written = kanjiForms.isEmpty() || usuallyKana ? reading : preferredText(kanjiForms);
        boolean common = anyCommon(kanjiForms) || anyCommon(kanaForms);
        List<String> meanings = new ArrayList<>();
        for (int i = 0; i < Math.min(MAX_GLOSSES, glosses.size()); i++) {
            meanings.add(clean(glosses.get(i).getAsJsonObject().get("text").getAsString()));
        }
        return new String[] {
            clean(written),
            clean(reading),
            partOfSpeech(firstSense.getAsJsonArray("partOfSpeech")),
            common ? "1" : "0",
            String.join("; ", meanings)
        };
    }

    /** The first form marked common, or the first form if none is. */
    private static String preferredText(JsonArray forms) {
        for (JsonElement form : forms) {
            if (form.getAsJsonObject().get("common").getAsBoolean()) {
                return form.getAsJsonObject().get("text").getAsString();
            }
        }
        return forms.get(0).getAsJsonObject().get("text").getAsString();
    }

    private static boolean anyCommon(JsonArray forms) {
        for (JsonElement form : forms) {
            if (form.getAsJsonObject().get("common").getAsBoolean()) {
                return true;
            }
        }
        return false;
    }

    /** Collapses JMdict's detailed part-of-speech tags into the few kinds the quiz compares. */
    private static String partOfSpeech(JsonArray tags) {
        List<String> tagList = new ArrayList<>();
        tags.forEach(tag -> tagList.add(tag.getAsString()));
        if (tagList.stream().anyMatch(tag -> tag.startsWith("adj-i") || tag.equals("adj-na"))) {
            return "adjective";
        }
        // "vs" marks a noun that can take する, such as 勉強; it is still a noun.
        if (tagList.stream().anyMatch(tag -> tag.startsWith("v") && !tag.equals("vs"))) {
            return "verb";
        }
        if (tagList.stream().anyMatch(tag -> tag.startsWith("n") || tag.equals("pn"))) {
            return "noun";
        }
        if (tagList.contains("adv")) {
            return "adverb";
        }
        if (tagList.contains("exp") || tagList.contains("int")) {
            return "expression";
        }
        return "other";
    }

    private static boolean contains(JsonArray array, String value) {
        for (JsonElement element : array) {
            if (element.getAsString().equals(value)) {
                return true;
            }
        }
        return false;
    }

    /** Tabs and line breaks would break the file's format, and ";" separates meanings. */
    private static String clean(String text) {
        return text.replace('\t', ' ').replace('\n', ' ').replace(';', ',').strip();
    }

    private static boolean isKanji(int codePoint) {
        return Character.UnicodeScript.of(codePoint) == Character.UnicodeScript.HAN;
    }
}
