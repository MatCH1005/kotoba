package com.matt.flashcards;

/** The broad kind of word, so quiz choices can be the same kind as the right answer. */
enum PartOfSpeech {
    VERB,
    NOUN,
    ADJECTIVE,
    ADVERB,
    EXPRESSION,
    OTHER;

    static PartOfSpeech fromCode(String code) {
        return switch (code) {
            case "verb" -> VERB;
            case "noun" -> NOUN;
            case "adjective" -> ADJECTIVE;
            case "adverb" -> ADVERB;
            case "expression" -> EXPRESSION;
            default -> OTHER;
        };
    }

    /** A guess for a word that is not in the dictionary: English verbs start with "to". */
    static PartOfSpeech guessFromMeaning(String meaning) {
        return meaning.strip().toLowerCase().startsWith("to ") ? VERB : NOUN;
    }
}
