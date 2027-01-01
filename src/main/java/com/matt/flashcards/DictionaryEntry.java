package com.matt.flashcards;

/**
 * One word in the bundled JMdict dictionary: how it is written, its kana reading, what kind of
 * word it is, whether it is an everyday ("common") word, and its meaning (up to three English
 * glosses separated by "; ").
 */
record DictionaryEntry(
        String written, String reading, PartOfSpeech partOfSpeech, boolean common, String meaning) {

    /** The first English gloss, such as "to eat" for "to eat; to live on". */
    String firstMeaning() {
        int separator = meaning.indexOf("; ");
        return separator < 0 ? meaning : meaning.substring(0, separator);
    }

    /** The reading, unless it is the same as how the word is written (as for kana-only words). */
    String readingIfDifferent() {
        return reading.equals(written) ? "" : reading;
    }

    /** A new card for this word in {@code deck}, with its reading and meaning filled in. */
    Card toCard(Deck deck) {
        return new Card(written, readingIfDifferent(), meaning, "").withDeck(deck, true);
    }
}
