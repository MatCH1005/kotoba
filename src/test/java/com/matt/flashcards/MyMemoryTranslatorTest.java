package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.http.HttpClient;
import org.junit.jupiter.api.Test;

class MyMemoryTranslatorTest {

    @Test
    void readsTheTranslationFromTheReply() throws Exception {
        String reply = """
                {"responseData":{"translatedText":"here I go","match":1},"quotaFinished":false,
                 "responseDetails":"","responseStatus":200,"matches":[]}""";

        assertEquals("here I go", MyMemoryTranslator.parse(200, reply));
    }

    @Test
    void explainsWhenTheDailyLimitIsUsedUp() {
        String reply = """
                {"responseData":{"translatedText":"MYMEMORY WARNING: YOU USED ALL AVAILABLE FREE TRANSLATIONS FOR TODAY"},
                 "quotaFinished":true,"responseStatus":429}""";

        Translator.TranslationException problem =
                assertThrows(Translator.TranslationException.class, () -> MyMemoryTranslator.parse(200, reply));
        assertTrue(problem.getMessage().contains("daily limit"), problem.getMessage());
    }

    @Test
    void explainsAnErrorStatusSentAsText() {
        String reply = """
                {"responseData":{"translatedText":"INVALID LANGUAGE PAIR"},"responseDetails":"INVALID LANGUAGE PAIR",
                 "responseStatus":"403"}""";

        Translator.TranslationException problem =
                assertThrows(Translator.TranslationException.class, () -> MyMemoryTranslator.parse(200, reply));
        assertTrue(problem.getMessage().contains("invalid language pair"), problem.getMessage());
    }

    @Test
    void refusesTextLongerThanMyMemoryAllowsWithoutSendingIt() {
        // Each Japanese character is 3 bytes, so 200 of them is over the 500-byte limit.
        String tooLong = "あ".repeat(200);
        MyMemoryTranslator translator = new MyMemoryTranslator(HttpClient.newHttpClient());

        assertThrows(Translator.TranslationException.class,
                () -> translator.translate(tooLong, TranslationDirection.JAPANESE_TO_ENGLISH));
    }
}
