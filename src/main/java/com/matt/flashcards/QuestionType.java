package com.matt.flashcards;

import java.util.Locale;

/** The kinds of quiz question: which side of the card is shown, and which side is chosen. */
enum QuestionType {
    /** See the Japanese word, pick its meaning. */
    PICK_MEANING,
    /** See the meaning, pick the Japanese word. */
    PICK_WORD;

    /** What a choice button shows for this type of question. */
    String choiceText(QuizChoice choice) {
        return this == PICK_MEANING ? choice.meaning() : choice.word();
    }

    @Override
    public String toString() {
        return Text.get("questionType." + name().toLowerCase(Locale.ROOT));
    }
}
