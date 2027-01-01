package com.matt.flashcards;

import java.io.IOException;
import java.util.Optional;
import java.util.function.Function;

/**
 * Chooses who translates: Claude when the user has saved an API key, MyMemory otherwise. If
 * Claude fails (no internet, no credits, a wrong key), MyMemory translates instead, and the
 * result says why Claude wasn't used.
 */
final class TranslationService {

    private final ApiKeyStore keys;
    private final Function<String, Translator> claudeWithKey;
    private final Translator myMemory;

    TranslationService(ApiKeyStore keys, Function<String, Translator> claudeWithKey, Translator myMemory) {
        this.keys = keys;
        this.claudeWithKey = claudeWithKey;
        this.myMemory = myMemory;
    }

    /** The engine the next translation will use, as far as can be told without trying it. */
    TranslationResult.Engine preferredEngine() {
        return keys.hasKey() ? TranslationResult.Engine.CLAUDE : TranslationResult.Engine.MYMEMORY;
    }

    /** Translates {@code text}; this waits for the internet, so call it off the UI thread. */
    TranslationResult translate(String text, TranslationDirection direction) throws Translator.TranslationException {
        String cleaned = text.strip();
        if (cleaned.isEmpty()) {
            throw new Translator.TranslationException("Type something to translate first.");
        }
        Optional<String> key;
        String keyProblem = "";
        try {
            key = keys.key();
        } catch (IOException e) {
            key = Optional.empty();
            keyProblem = e.getMessage();
        }
        if (key.isEmpty()) {
            TranslationResult basic = myMemory.translate(cleaned, direction);
            return keyProblem.isEmpty() ? basic : basic.withFallbackReason(keyProblem);
        }
        try {
            return claudeWithKey.apply(key.get()).translate(cleaned, direction);
        } catch (Translator.TranslationException claudeProblem) {
            try {
                return myMemory.translate(cleaned, direction).withFallbackReason(claudeProblem.getMessage());
            } catch (Translator.TranslationException myMemoryProblem) {
                // Claude's problem is the one to fix, since the user chose Claude.
                throw claudeProblem;
            }
        }
    }
}
