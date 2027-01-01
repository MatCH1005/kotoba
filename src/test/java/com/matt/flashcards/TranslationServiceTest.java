package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TranslationServiceTest {

    private static final String KEY = "sk-ant-test-key-1234";

    @TempDir
    Path folder;

    private final Translator myMemory = (text, direction) ->
            TranslationResult.basic(text, direction, "from MyMemory", TranslationResult.Engine.MYMEMORY);
    private final Translator workingClaude = (text, direction) ->
            TranslationResult.basic(text, direction, "from Claude", TranslationResult.Engine.CLAUDE);
    private final Translator brokenClaude = (text, direction) -> {
        throw new Translator.TranslationException("Your Anthropic account is out of credits.");
    };

    private ApiKeyStore keys() {
        return new ApiKeyStore(folder.resolve("key.dat"), ApiKeyStoreTest.REVERSING);
    }

    @Test
    void usesMyMemoryWithoutAKey() throws Exception {
        TranslationService service = new TranslationService(keys(), key -> workingClaude, myMemory);

        TranslationResult result = service.translate("hello", TranslationDirection.ENGLISH_TO_JAPANESE);

        assertEquals(TranslationResult.Engine.MYMEMORY, service.preferredEngine());
        assertEquals("from MyMemory", result.translation());
    }

    @Test
    void usesClaudeWithTheSavedKey() throws Exception {
        ApiKeyStore keys = keys();
        keys.save(KEY);
        TranslationService service = new TranslationService(keys, key -> {
            assertEquals(KEY, key);
            return workingClaude;
        }, myMemory);

        TranslationResult result = service.translate("hello", TranslationDirection.ENGLISH_TO_JAPANESE);

        assertEquals(TranslationResult.Engine.CLAUDE, service.preferredEngine());
        assertEquals("from Claude", result.translation());
    }

    @Test
    void fallsBackToMyMemoryAndSaysWhyWhenClaudeFails() throws Exception {
        ApiKeyStore keys = keys();
        keys.save(KEY);
        TranslationService service = new TranslationService(keys, key -> brokenClaude, myMemory);

        TranslationResult result = service.translate("hello", TranslationDirection.ENGLISH_TO_JAPANESE);

        assertEquals(TranslationResult.Engine.MYMEMORY, result.engine());
        assertTrue(result.fallbackReason().contains("out of credits"));
    }

    @Test
    void refusesEmptyText() {
        TranslationService service = new TranslationService(keys(), key -> workingClaude, myMemory);

        assertThrows(Translator.TranslationException.class,
                () -> service.translate("   ", TranslationDirection.ENGLISH_TO_JAPANESE));
    }
}
