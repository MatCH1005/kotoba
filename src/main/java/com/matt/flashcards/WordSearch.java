package com.matt.flashcards;

import java.util.function.Predicate;

/**
 * Matching words against what the user types in a search box: the Japanese, the reading, or the
 * meaning may contain it. Upper and lower case, and hiragana and katakana, count as the same, so
 * "ねこ" finds ネコ and "Cat" finds "cat".
 */
final class WordSearch {

    private WordSearch() {
    }

    /** Cards matching {@code query}; a blank query matches every card. */
    static Predicate<Card> matching(String query) {
        String wanted = normalize(query);
        if (wanted.isEmpty()) {
            return card -> true;
        }
        return card -> matches(wanted, card.word(), card.reading(), card.meaning());
    }

    /** Whether any of {@code fields} contains {@code normalizedQuery}, ignoring case and kana type. */
    static boolean matches(String normalizedQuery, String... fields) {
        for (String field : fields) {
            if (normalize(field).contains(normalizedQuery)) {
                return true;
            }
        }
        return false;
    }

    /** Lower-cased and trimmed, with katakana turned into hiragana. */
    static String normalize(String text) {
        StringBuilder normalized = new StringBuilder(text.length());
        text.strip().toLowerCase().codePoints().forEach(codePoint -> {
            // Katakana ァ (U+30A1) to ヶ (U+30F6) sit exactly 0x60 above the matching hiragana.
            boolean katakana = codePoint >= 0x30A1 && codePoint <= 0x30F6;
            normalized.appendCodePoint(katakana ? codePoint - 0x60 : codePoint);
        });
        return normalized.toString();
    }
}
