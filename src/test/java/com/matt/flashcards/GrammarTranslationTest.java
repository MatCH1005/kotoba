package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class GrammarTranslationTest {

    /** Fields that are Japanese, links, or names, and so never translated. */
    private static final Set<String> NOT_TRANSLATED = Set.of("id", "japanese", "reading", "romaji", "url",
            "japaneseTitle", "speaker", "lesson", "level");

    @AfterEach
    void backToEnglish() {
        Text.setLanguage(Language.ENGLISH);
    }

    private static JsonElement read(String file) throws IOException {
        try (InputStream in = GrammarTranslationTest.class.getResourceAsStream(file)) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
    }

    private static void collectStrings(JsonElement tree, Set<String> strings) {
        if (tree.isJsonPrimitive() && tree.getAsJsonPrimitive().isString()) {
            strings.add(tree.getAsString());
        } else if (tree.isJsonArray()) {
            tree.getAsJsonArray().forEach(item -> collectStrings(item, strings));
        } else if (tree.isJsonObject()) {
            tree.getAsJsonObject().entrySet().forEach(entry -> collectStrings(entry.getValue(), strings));
        }
    }

    /** The English in {@code tree} that should have a translation: not Japanese, a link, or a name. */
    private static void collectEnglish(JsonElement tree, String field, List<String> english) {
        if (tree.isJsonPrimitive() && tree.getAsJsonPrimitive().isString()) {
            if (!NOT_TRANSLATED.contains(field) && tree.getAsString().matches("(?s).*[A-Za-z]{2}.*")) {
                english.add(tree.getAsString());
            }
        } else if (tree.isJsonArray()) {
            tree.getAsJsonArray().forEach(item -> collectEnglish(item, field, english));
        } else if (tree.isJsonObject()) {
            tree.getAsJsonObject().entrySet().stream()
                    // Link titles name English web pages, so they stay as they are.
                    .filter(entry -> !entry.getKey().equals("links"))
                    .forEach(entry -> collectEnglish(entry.getValue(), entry.getKey(), english));
        }
    }

    @Test
    void everyTranslationMatchesALineInTheLessons() throws IOException {
        Set<String> english = new HashSet<>();
        collectStrings(read("grammar-lessons.json"), english);
        collectStrings(read("grammar-immersion.json"), english);

        for (String translated : GrammarTranslation.pairs().keySet()) {
            assertTrue(english.contains(translated), "no English line reads: " + translated);
        }
    }

    @Test
    void everyLessonHasNoEnglishLeft() throws IOException {
        Map<String, String> pairs = GrammarTranslation.pairs();
        List<String> untranslated = new ArrayList<>();
        for (JsonElement level : read("grammar-lessons.json").getAsJsonObject().getAsJsonArray("levels")) {
            for (JsonElement lesson : level.getAsJsonObject().getAsJsonArray("lessons")) {
                List<String> english = new ArrayList<>();
                collectEnglish(lesson, "", english);
                english.stream().filter(line -> !pairs.containsKey(line)).forEach(untranslated::add);
            }
        }
        // A new or reworded lesson line needs its Chinese in grammar_zh_TW.json too.
        assertEquals(List.of(), untranslated);
    }

    @Test
    void inChineseALessonIsChineseButItsJapaneseAndAnswersStayTheSame() throws IOException {
        GrammarLesson english = GrammarGuide.load().allLessons().getFirst();
        Text.setLanguage(Language.TRADITIONAL_CHINESE);

        GrammarLesson chinese = GrammarGuide.load().allLessons().getFirst();

        assertEquals("句子、です 和問句", chinese.title());
        assertEquals(english.japaneseTitle(), chinese.japaneseTitle());
        assertEquals(english.questions().getFirst().prompt(), chinese.questions().getFirst().prompt());
        assertEquals(english.questions().getFirst().choices(), chinese.questions().getFirst().choices());
        assertEquals(english.questions().getFirst().answer(), chinese.questions().getFirst().answer());
        assertEquals("我是 Ken。", chinese.questions().getFirst().hint());
    }
}
