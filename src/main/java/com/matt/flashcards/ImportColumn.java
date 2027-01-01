package com.matt.flashcards;

import java.util.Locale;
import java.util.Set;

/** What a column in an imported file holds. */
enum ImportColumn {
    WORD(Set.of("word", "japanese", "kanji", "term", "front", "vocab", "vocabulary", "単語")),
    READING(Set.of("reading", "kana", "hiragana", "furigana", "pronunciation", "読み")),
    MEANING(Set.of("meaning", "english", "definition", "back", "translation", "意味")),
    EXAMPLE(Set.of("example", "sentence", "example sentence", "例文")),
    SKIP(Set.of());

    private final Set<String> headerNames;

    ImportColumn(Set<String> headerNames) {
        this.headerNames = headerNames;
    }

    /** The column a header cell such as "Meaning" or "English" names, or SKIP if none. */
    static ImportColumn fromHeader(String headerCell) {
        String name = headerCell.strip().toLowerCase();
        for (ImportColumn column : values()) {
            if (column.headerNames.contains(name)) {
                return column;
            }
        }
        return SKIP;
    }

    @Override
    public String toString() {
        return Text.get("column." + name().toLowerCase(Locale.ROOT));
    }
}
