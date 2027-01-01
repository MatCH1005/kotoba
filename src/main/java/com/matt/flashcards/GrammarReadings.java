package com.matt.flashcards;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/**
 * Readings for grammar questions and their choices: the Japanese in hiragana and romaji, made
 * from the dictionary's words like the Translate page does. Shown quietly under the Japanese.
 */
final class GrammarReadings {

    private GrammarReadings() {
    }

    /**
     * How {@code text} is read, such as "わたし ＿ がくせい です。 · watashi ＿ gakusei desu.", or
     * "" if it isn't mostly Japanese or the dictionary isn't loaded yet. Text already all in kana
     * just gets its romaji, since the hiragana would only repeat it.
     */
    static String of(SentenceWords words, String text) {
        if (words == null || text.isBlank()
                || TranslationDirection.forText(text, TranslationDirection.ENGLISH_TO_JAPANESE)
                        != TranslationDirection.JAPANESE_TO_ENGLISH) {
            return "";
        }
        String hiragana = words.readingOf(text).hiragana();
        String romaji = Romaji.of(hiragana);
        boolean alreadyKana = hiragana.replace(" ", "").equals(Romaji.toHiragana(text.strip()).replace(" ", ""));
        return alreadyKana ? romaji : hiragana + "  ·  " + romaji;
    }

    /** A label for {@code text}'s reading, hidden when there is none. */
    static Label label(SentenceWords words, String text) {
        Label reading = new Label(of(words, text));
        reading.getStyleClass().add("question-reading");
        reading.setWrapText(true);
        boolean shown = !reading.getText().isEmpty();
        reading.setVisible(shown);
        reading.setManaged(shown);
        return reading;
    }

    /** A choice for a button: its text, with its reading in small letters underneath. */
    static Node choice(SentenceWords words, String text) {
        Label main = new Label(text);
        main.setWrapText(true);
        main.getStyleClass().add("choice-text");
        VBox box = new VBox(2, main, label(words, text));
        box.setMouseTransparent(true);
        return box;
    }
}
