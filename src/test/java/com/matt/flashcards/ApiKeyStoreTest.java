package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ApiKeyStoreTest {

    /** A stand-in for Windows' encryption that just reverses the text, so tests run anywhere. */
    static final ApiKeyStore.Protector REVERSING = new ApiKeyStore.Protector() {
        @Override
        public String protect(String secret) {
            return new StringBuilder(secret).reverse().toString();
        }

        @Override
        public String unprotect(String protectedText) {
            return new StringBuilder(protectedText).reverse().toString();
        }
    };

    private static final String KEY = "sk-ant-api03-abcdefghijklmnop-x7Qa";

    @TempDir
    Path folder;

    @Test
    void aSavedKeyIsStoredEncryptedAndSurvivesARestart() throws Exception {
        Path file = folder.resolve("key.dat");
        new ApiKeyStore(file, REVERSING).save("  " + KEY + "\n");

        assertFalse(Files.readString(file, StandardCharsets.UTF_8).contains(KEY), "the file must not hold the plain key");
        ApiKeyStore afterRestart = new ApiKeyStore(file, REVERSING);
        assertTrue(afterRestart.hasKey());
        assertEquals(Optional.of(KEY), afterRestart.key());
    }

    @Test
    void removingTheKeyDeletesIt() throws Exception {
        Path file = folder.resolve("key.dat");
        ApiKeyStore keys = new ApiKeyStore(file, REVERSING);
        keys.save(KEY);

        keys.remove();

        assertFalse(keys.hasKey());
        assertEquals(Optional.empty(), keys.key());
        assertFalse(Files.exists(file));
    }

    @Test
    void refusesTextThatIsNotAnAnthropicKey() {
        ApiKeyStore keys = new ApiKeyStore(folder.resolve("key.dat"), REVERSING);

        assertThrows(IllegalArgumentException.class, () -> keys.save(""));
        assertThrows(IllegalArgumentException.class, () -> keys.save("my password"));
        assertFalse(keys.hasKey());
    }

    @Test
    void showsOnlyTheEndOfTheKey() {
        assertEquals("sk-ant-…x7Qa", ApiKeyStore.masked(KEY));
    }
}
