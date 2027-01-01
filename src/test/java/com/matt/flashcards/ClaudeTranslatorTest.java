package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ClaudeTranslatorTest {

    private static final String REPLY = """
            {"id":"msg_1","type":"message","role":"assistant","stop_reason":"tool_use",
             "content":[{"type":"tool_use","id":"toolu_1","name":"show_translation","input":{
               "translation":"いい試合だった！",
               "japaneseReading":"いい しあい だった！",
               "words":[{"japanese":"いい","reading":"いい","meaning":"good"},
                        {"japanese":"試合","reading":"しあい","meaning":"match, game"},
                        {"japanese":"だった","reading":"だった","meaning":"was (casual past of だ)"}],
               "grammar":[{"part":"だった","explanation":"The casual past form of だ."}],
               "alternatives":[{"style":"Polite","japanese":"いい試合でした。","reading":"いい しあい でした。","english":"Said to strangers"}],
               "note":"GG is often just said as GG in Japanese too."}}]}""";

    @Test
    void readsTheTranslationAndItsExplanations() throws Exception {
        TranslationResult result = ClaudeTranslator.parse(200, REPLY, "good game!", TranslationDirection.ENGLISH_TO_JAPANESE);

        assertEquals("いい試合だった！", result.translation());
        assertEquals(TranslationResult.Engine.CLAUDE, result.engine());
        assertEquals("ii shiai datta!", result.romaji());
        assertEquals(3, result.words().size());
        assertEquals("shiai", result.words().get(1).romaji());
        assertEquals("だった", result.grammar().getFirst().part());
        assertEquals("ii shiai deshita.", result.alternatives().getFirst().romaji());
        assertTrue(result.note().contains("GG"));
    }

    @Test
    void explainsAWrongKey() {
        String reply = """
                {"type":"error","error":{"type":"authentication_error","message":"invalid x-api-key"}}""";

        Translator.TranslationException problem = assertThrows(Translator.TranslationException.class,
                () -> ClaudeTranslator.parse(401, reply, "hi", TranslationDirection.ENGLISH_TO_JAPANESE));
        assertTrue(problem.getMessage().contains("didn't accept your API key"), problem.getMessage());
    }

    @Test
    void explainsAnEmptyCreditBalance() {
        String reply = """
                {"type":"error","error":{"type":"invalid_request_error",
                 "message":"Your credit balance is too low to access the Anthropic API."}}""";

        assertTrue(ClaudeTranslator.problem(400, reply).contains("out of credits"));
    }

    @Test
    void theRequestAsksForTheTranslationButNeverContainsTheKey() {
        String body = ClaudeTranslator.requestBody("ナイス！", TranslationDirection.JAPANESE_TO_ENGLISH);

        assertTrue(body.contains("from Japanese to English"));
        assertTrue(body.contains("ナイス！"));
        assertTrue(body.contains("\"tool_choice\""));
        assertFalse(body.contains("sk-ant-"));
    }
}
