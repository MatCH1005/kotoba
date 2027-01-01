package com.matt.flashcards;

import java.util.List;

/**
 * One translation and, when Claude made it, the extras for learning from it: the Japanese in
 * hiragana, a word-by-word breakdown, grammar notes, and casual and polite ways to say it.
 * MyMemory gives only the translation, so the extras are empty for it.
 *
 * @param japaneseReading the Japanese side in hiragana with spaces between words, or "" if unknown
 * @param note a short note about slang, gaming terms, or tone, or ""
 * @param fallbackReason why Claude wasn't used even though a key is saved, or ""
 */
record TranslationResult(
        String source,
        TranslationDirection direction,
        String translation,
        Engine engine,
        String japaneseReading,
        List<VocabularyWord> words,
        List<GrammarNote> grammar,
        List<Alternative> alternatives,
        String note,
        String fallbackReason) {

    /** Which service made the translation. */
    enum Engine {
        CLAUDE("Claude"),
        MYMEMORY("MyMemory");

        private final String displayName;

        Engine(String displayName) {
            this.displayName = displayName;
        }

        String displayName() {
            return displayName;
        }
    }

    /** One word or piece of the Japanese text, with its reading in hiragana. */
    record VocabularyWord(String japanese, String reading, String meaning) {

        String romaji() {
            return Romaji.of(reading);
        }
    }

    /** A grammar point: the Japanese piece it is about, and a short explanation. */
    record GrammarNote(String part, String explanation) {
    }

    /** Another way to say it, such as "Casual" or "Polite", with its reading and what it sounds like. */
    record Alternative(String style, String japanese, String reading, String english) {

        String romaji() {
            return Romaji.of(reading);
        }
    }

    TranslationResult {
        // Saved history or a service may leave parts out; treat them as empty.
        japaneseReading = orEmpty(japaneseReading);
        note = orEmpty(note);
        fallbackReason = orEmpty(fallbackReason);
        words = words == null ? List.of() : List.copyOf(words);
        grammar = grammar == null ? List.of() : List.copyOf(grammar);
        alternatives = alternatives == null ? List.of() : List.copyOf(alternatives);
    }

    /** A plain translation, with no extras, as MyMemory gives. */
    static TranslationResult basic(String source, TranslationDirection direction, String translation, Engine engine) {
        return new TranslationResult(source, direction, translation, engine, "", List.of(), List.of(), List.of(), "", "");
    }

    TranslationResult withFallbackReason(String reason) {
        return new TranslationResult(source, direction, translation, engine, japaneseReading, words, grammar,
                alternatives, note, reason);
    }

    /** The Japanese side: the translation when translating into Japanese, otherwise the text typed in. */
    String japaneseText() {
        return direction == TranslationDirection.ENGLISH_TO_JAPANESE ? translation : source;
    }

    /** The Japanese side in hiragana, or "" if it has kanji and no reading was given. */
    String hiragana() {
        if (!japaneseReading.isBlank()) {
            return japaneseReading;
        }
        return Romaji.isAllKana(japaneseText()) ? Romaji.toHiragana(japaneseText()) : "";
    }

    /** The Japanese side in romaji, or "" if it isn't known how it is read. */
    String romaji() {
        String hiragana = hiragana();
        return hiragana.isEmpty() ? "" : Romaji.of(hiragana);
    }

    private static String orEmpty(String text) {
        return text == null ? "" : text;
    }
}
