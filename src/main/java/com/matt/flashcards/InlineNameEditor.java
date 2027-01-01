package com.matt.flashcards;

import java.util.function.Function;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * A name box with save and cancel buttons, shown inside the app instead of a popup. Enter saves,
 * Escape cancels, and a problem with the name is shown in red under the box.
 */
class InlineNameEditor extends VBox {

    private final TextField nameField = new TextField();
    private final Label error = new Label();
    private final Function<String, String> onSave;
    private final Runnable onClose;

    /**
     * @param onSave tries to use the name; returns an error message to show, or null if it worked
     * @param onClose called after a successful save or a cancel, to hide this editor
     */
    InlineNameEditor(String saveKey, Function<String, String> onSave, Runnable onClose) {
        this.onSave = onSave;
        this.onClose = onClose;

        nameField.promptTextProperty().bind(Text.bind("decks.namePrompt"));
        nameField.setOnAction(event -> save());
        nameField.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                onClose.run();
            }
        });
        nameField.textProperty().addListener((observable, oldText, newText) -> error.setText(""));

        Button saveButton = new Button();
        saveButton.textProperty().bind(Text.bind(saveKey));
        saveButton.getStyleClass().add("primary");
        saveButton.setOnAction(event -> save());
        Button cancelButton = new Button();
        cancelButton.textProperty().bind(Text.bind("common.cancel"));
        cancelButton.setOnAction(event -> onClose.run());

        error.getStyleClass().add("error");
        error.setWrapText(true);

        setSpacing(8);
        getChildren().addAll(nameField, new HBox(8, saveButton, cancelButton), error);
    }

    /** Fills in {@code initialName}, selects it, and puts the cursor in the box. */
    void start(String initialName) {
        nameField.setText(initialName);
        error.setText("");
        nameField.requestFocus();
        nameField.selectAll();
    }

    private void save() {
        String problem = onSave.apply(nameField.getText());
        if (problem == null) {
            onClose.run();
        } else {
            error.setText(problem);
            nameField.requestFocus();
        }
    }
}
