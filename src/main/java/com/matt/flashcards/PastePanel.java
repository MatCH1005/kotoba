package com.matt.flashcards;

import java.util.List;
import java.util.function.BiConsumer;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * "Paste a word list" on the Decks page: a box to paste words copied from anywhere, and (from All
 * words) a name for the new deck. Preview reads them ({@link PastedWords}) into the same preview as
 * a CSV file.
 */
class PastePanel extends VBox {

    private final TextArea pasted = new TextArea();
    private final Label nameLabel = Text.label("paste.newDeckName");
    private final TextField deckName = new TextField();
    /** "Words go into First deck", in place of the new deck's name when a deck is open. */
    private final Label goesInto = new Label();
    private final Label problem = new Label();
    private boolean newDeck = true;

    /**
     * @param onPreview shows the preview for the deck name and the rows read from the pasted text
     * @param onCancel closes the panel
     */
    PastePanel(BiConsumer<String, List<List<String>>> onPreview, Runnable onCancel) {
        Label title = Text.label("paste.title");
        title.getStyleClass().add("section-title");
        Label hint = Text.label("paste.hint");
        hint.setWrapText(true);
        hint.setMinHeight(Region.USE_PREF_SIZE);
        pasted.setPromptText("食べる たべる to eat\n飲む のむ to drink\n水 みず water");
        pasted.setPrefRowCount(6);
        // About five lines even when the page is short, so the pasted words can be read over.
        pasted.setMinHeight(130);
        pasted.setWrapText(false);

        nameLabel.setMinWidth(Region.USE_PREF_SIZE);
        goesInto.getStyleClass().add("progress");
        deckName.setPrefColumnCount(18);
        Button preview = new Button();
        preview.textProperty().bind(Text.bind("paste.preview"));
        preview.getStyleClass().add("primary");
        preview.setOnAction(event -> {
            String name = deckName.getText().strip();
            List<List<String>> rows = PastedWords.read(pasted.getText());
            if (rows.isEmpty()) {
                showProblem(Text.get("paste.needWords"));
            } else if (newDeck && name.isEmpty()) {
                showProblem(Text.get("paste.needName"));
            } else {
                showProblem("");
                onPreview.accept(name, rows);
            }
        });
        Button cancel = new Button();
        cancel.textProperty().bind(Text.bind("common.cancel"));
        cancel.setOnAction(event -> onCancel.run());
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox actions = new HBox(10, nameLabel, deckName, goesInto, spacer, preview, cancel);
        actions.setAlignment(Pos.CENTER_LEFT);
        problem.getStyleClass().add("error");
        problem.setWrapText(true);
        showProblem("");

        setSpacing(10);
        getChildren().addAll(title, hint, pasted, actions, problem);
    }

    /**
     * Empties the box, ready for the next paste, and puts the cursor in it.
     *
     * @param openDeckName the deck the words will go into, or null to ask for a new deck's name
     */
    void open(String openDeckName) {
        pasted.clear();
        newDeck = openDeckName == null;
        deckName.setText(Text.get("paste.defaultName"));
        goesInto.setText(newDeck ? "" : Text.get("paste.goesInto", openDeckName));
        for (Region part : List.of(nameLabel, deckName)) {
            part.setVisible(newDeck);
            part.setManaged(newDeck);
        }
        goesInto.setVisible(!newDeck);
        goesInto.setManaged(!newDeck);
        showProblem("");
        pasted.requestFocus();
    }

    private void showProblem(String message) {
        problem.setText(message);
        problem.setVisible(!message.isEmpty());
        problem.setManaged(!message.isEmpty());
    }
}
