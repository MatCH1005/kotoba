package com.matt.flashcards;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * A red bar inside the app that asks the user to confirm something destructive, used instead of a
 * popup. Hidden until {@link #ask} is called; Escape cancels.
 */
class ConfirmBar extends HBox {

    private final Label question = new Label();
    private final Label details = new Label();
    private final Button confirmButton = new Button();
    private Runnable onConfirm = () -> { };

    ConfirmBar() {
        question.getStyleClass().add("confirm-question");
        details.setWrapText(true);
        VBox text = new VBox(4, question, details);
        HBox.setHgrow(text, Priority.ALWAYS);

        confirmButton.getStyleClass().add("danger");
        confirmButton.setOnAction(event -> {
            hide();
            onConfirm.run();
        });
        Button cancelButton = new Button();
        cancelButton.textProperty().bind(Text.bind("common.cancel"));
        cancelButton.setOnAction(event -> hide());
        setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                hide();
            }
        });

        getStyleClass().add("confirm-bar");
        setSpacing(12);
        setAlignment(Pos.CENTER_LEFT);
        getChildren().addAll(text, confirmButton, cancelButton);
        hide();
    }

    /** Shows the bar; {@code onConfirm} runs only if the user clicks the confirm button. */
    void ask(String questionText, String detailsText, String confirmText, Runnable onConfirm) {
        this.onConfirm = onConfirm;
        question.setText(questionText);
        details.setText(detailsText);
        details.setVisible(!detailsText.isEmpty());
        details.setManaged(!detailsText.isEmpty());
        confirmButton.setText(confirmText);
        setVisible(true);
        setManaged(true);
        confirmButton.requestFocus();
    }

    void hide() {
        setVisible(false);
        setManaged(false);
    }
}
