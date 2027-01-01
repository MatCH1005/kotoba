package com.matt.flashcards;

/**
 * One choice in a quiz question: a word with its reading and (shortened) meaning. Depending on the
 * question type, the button shows the meaning or the word; the other parts are shown after
 * answering, so the user learns what each wrong choice was.
 */
public record QuizChoice(String word, String reading, String meaning) {

    static QuizChoice of(Card card) {
        return new QuizChoice(card.word(), card.reading(), card.meaning());
    }

    static QuizChoice of(DictionaryEntry entry) {
        return new QuizChoice(entry.written(), entry.reading(), entry.firstMeaning());
    }

    /** The word with its reading, such as "食べ物 (たべもの)", or just the word if it has none. */
    String wordWithReading() {
        return reading.isEmpty() || reading.equals(word) ? word : word + " (" + reading + ")";
    }
}
