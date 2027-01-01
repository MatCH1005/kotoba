package com.matt.flashcards;

import java.util.List;
import java.util.function.Consumer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * "Similar words", under the Dictionary's results: the selected word's sound-alikes and
 * look-alikes ({@link DistractorPicker#alikes}), so words like 箸, 橋, and 端 (all はし) can be
 * told apart. Clicking one looks it up.
 */
class SimilarWords extends VBox {

    /** How many words each group shows, so the panel stays short and the results stay in view. */
    static final int MOST_SHOWN = 5;
    private static final double LABEL_WIDTH = 96;

    private final Consumer<String> lookUp;
    private final Label title = new Label();
    private final FlowPane soundAlike = new FlowPane(14, 4);
    private final FlowPane lookAlike = new FlowPane(14, 4);
    private final Label none = new Label();

    /** @param lookUp searches the Dictionary for a word that was clicked */
    SimilarWords(Consumer<String> lookUp) {
        this.lookUp = lookUp;
        title.getStyleClass().add("section-title");
        none.getStyleClass().add("progress");
        none.setWrapText(true);
        getStyleClass().add("lesson-card");
        setPadding(new Insets(10, 16, 10, 16));
        setSpacing(6);
        getChildren().addAll(title, group("similar.soundsAlike", soundAlike), group("similar.looksAlike", lookAlike), none);
        // Each row of words wraps at the panel's width (less the label), not FlowPane's narrow
        // default, which made the rows as tall as if they had wrapped several times.
        for (FlowPane words : List.of(soundAlike, lookAlike)) {
            words.prefWrapLengthProperty().bind(widthProperty().subtract(LABEL_WIDTH + 60));
        }
        hide();
    }

    /** One row of words; {@code nameKey} is its label in {@link Text}. */
    private static HBox group(String nameKey, FlowPane words) {
        Label label = new Label();
        label.textProperty().bind(Text.bind(nameKey));
        label.getStyleClass().add("app-search-kind");
        // One width for both labels, so the two rows of words start in line.
        label.setMinWidth(LABEL_WIDTH);
        label.setPrefWidth(LABEL_WIDTH);
        HBox.setHgrow(words, Priority.ALWAYS);
        words.setMinWidth(0);
        words.setAlignment(Pos.CENTER_LEFT);
        HBox row = new HBox(12, label, words);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    /** Shows the words that sound or look like {@code entry}. */
    void show(DictionaryEntry entry, DistractorPicker picker) {
        DistractorPicker.Alikes alikes =
                picker.alikes(entry.written(), entry.reading(), entry.firstMeaning(), MOST_SHOWN);
        title.setText(Text.get("similar.title", entry.written()));
        fill(soundAlike, alikes.soundAlike());
        fill(lookAlike, alikes.lookAlike());
        none.setText(Text.get("similar.none", entry.written()));
        setShown(none, alikes.isEmpty());
        setShown(soundAlike.getParent(), !alikes.soundAlike().isEmpty());
        setShown(lookAlike.getParent(), !alikes.lookAlike().isEmpty());
        setShown(this, true);
    }

    void hide() {
        setShown(this, false);
    }

    private void fill(FlowPane words, List<QuizChoice> choices) {
        words.getChildren().clear();
        for (QuizChoice choice : choices) {
            Hyperlink link = new Hyperlink(choice.wordWithReading() + "  " + choice.meaning());
            link.getStyleClass().add("web-link");
            link.setOnAction(event -> lookUp.accept(choice.word()));
            words.getChildren().add(link);
        }
    }

    private static void setShown(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }
}
