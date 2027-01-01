package com.matt.flashcards;

import java.util.Locale;

/** Which way the Translate page translates. */
enum TranslationDirection {
    ENGLISH_TO_JAPANESE("English", "Japanese", "en", "ja"),
    JAPANESE_TO_ENGLISH("Japanese", "English", "ja", "en");

    private final String fromName;
    private final String toName;
    private final String fromCode;
    private final String toCode;

    TranslationDirection(String fromName, String toName, String fromCode, String toCode) {
        this.fromName = fromName;
        this.toName = toName;
        this.fromCode = fromCode;
        this.toCode = toCode;
    }

    String fromName() {
        return fromName;
    }

    String toName() {
        return toName;
    }

    /** The language translated from, named in the chosen language, for the page (Claude is told {@link #fromName}). */
    String shownFromName() {
        return Text.get("lang." + fromName.toLowerCase(Locale.ROOT));
    }

    String shownToName() {
        return Text.get("lang." + toName.toLowerCase(Locale.ROOT));
    }

    /** The two-letter code of the language translated from, such as "en". */
    String fromCode() {
        return fromCode;
    }

    String toCode() {
        return toCode;
    }

    TranslationDirection swapped() {
        return this == ENGLISH_TO_JAPANESE ? JAPANESE_TO_ENGLISH : ENGLISH_TO_JAPANESE;
    }

    /**
     * The direction that fits {@code text}: Japanese to English if it is mostly Japanese, English
     * to Japanese if it is mostly English letters, and {@code current} if it can't tell (such as
     * for numbers or emoji only).
     */
    static TranslationDirection forText(String text, TranslationDirection current) {
        int japanese = 0;
        int latin = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (isJapanese(c)) {
                japanese++;
            } else if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) {
                latin++;
            }
        }
        if (japanese == 0 && latin == 0) {
            return current;
        }
        // A Japanese character carries much more than one English letter does.
        return japanese * 3 >= latin ? JAPANESE_TO_ENGLISH : ENGLISH_TO_JAPANESE;
    }

    /** Hiragana, katakana (including ー), or kanji. */
    static boolean isJapanese(char c) {
        return (c >= '぀' && c <= 'ヿ') || (c >= '一' && c <= '鿿')
                || (c >= '㐀' && c <= '䶿') || (c >= 'ｦ' && c <= 'ﾟ');
    }
}
