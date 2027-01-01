package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class GrammarReadingsTest {

    private static SentenceWords words;

    @BeforeAll
    static void loadTheRealDictionary() throws IOException {
        words = JapaneseDictionary.load().sentenceWords();
    }

    @Test
    void readsAQuestionWithItsBlankAsAWordOfItsOwn() {
        assertEquals("わたし ＿ がくせい です。  ·  watashi ＿ gakusei desu.", GrammarReadings.of(words, "私＿学生です。"));
    }

    @Test
    void readsAChoiceWithKanji() {
        assertEquals("ねこ です。  ·  neko desu.", GrammarReadings.of(words, "猫です。"));
    }

    @Test
    void aKanaChoiceOnlyGetsItsRomaji() {
        assertEquals("ga", GrammarReadings.of(words, "が"));
        assertEquals("kureta", GrammarReadings.of(words, "くれた"));
    }

    @Test
    void englishPromptsAndAMissingDictionaryGetNoReading() {
        assertEquals("", GrammarReadings.of(words, "Which verb is irregular?"));
        assertEquals("", GrammarReadings.of(null, "私は学生です。"));
    }
}
