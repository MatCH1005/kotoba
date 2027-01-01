package com.matt.flashcards;

import java.io.IOException;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseEvent;

/**
 * A small 🔊 button that reads a Japanese word aloud with Windows' Japanese voice. It stays
 * hidden on computers without a Japanese voice, so nothing is shown that can't work.
 */
final class ListenButton {

    private ListenButton() {
    }

    /** A 🔊 button that reads aloud whatever {@code japanese} gives when clicked. */
    static Button of(JapaneseSpeaker speaker, Supplier<String> japanese) {
        Button button = new Button("🔊");
        button.getStyleClass().add("listen-button");
        Tooltip tooltip = Text.tooltip("listen");
        button.setTooltip(tooltip);
        button.setFocusTraversable(false);
        button.setVisible(false);
        button.setManaged(false);
        speaker.available().thenAccept(available -> Platform.runLater(() -> {
            button.setVisible(available);
            button.setManaged(available);
        }));
        button.setOnAction(event -> {
            String text = japanese.get();
            if (text == null || text.isBlank()) {
                return;
            }
            try {
                speaker.speak(text);
                tooltip.textProperty().bind(Text.bind("listen"));
            } catch (IOException e) {
                tooltip.textProperty().bind(Text.bind("audio.failed"));
            }
        });
        // Clicking 🔊 in a list shouldn't count toward a double-click that opens the word for editing.
        button.addEventHandler(MouseEvent.MOUSE_CLICKED, MouseEvent::consume);
        return button;
    }

    /**
     * What to read aloud for a word: its kana reading when it has one, which the voice always
     * pronounces right, otherwise the word itself.
     */
    static String speakable(String word, String reading) {
        return reading == null || reading.isBlank() ? word : reading;
    }
}
