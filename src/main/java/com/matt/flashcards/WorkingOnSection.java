package com.matt.flashcards;

import java.util.List;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * "Working on", a dropdown at the top of a deck on the Decks page: the deck's words to work on
 * ({@link StudyBatch}) with their labels, in two columns, so the user can see what Quiz and Review
 * will use when they choose those words.
 */
class WorkingOnSection extends VBox {

    /** Taller lists scroll, so the deck's full word list stays in view below. */
    private static final double MOST_HEIGHT = 230;
    private static final double LEAST_HEIGHT = 150;

    private final List<Card> cards;
    private final ReadOnlyIntegerProperty size;
    /** Closed until clicked, so the deck's full word list stays near the top. */
    private final TitledPane dropdown = new TitledPane();
    private final GridPane words = new GridPane();
    private final Label allMastered = new Label();

    WorkingOnSection(List<Card> cards, ReadOnlyIntegerProperty wordsToWorkOn) {
        this.cards = cards;
        size = wordsToWorkOn;
        dropdown.setExpanded(false);
        dropdown.setAnimated(false);
        dropdown.getStyleClass().add("translate-section");
        Label note = Text.label("workingOn.note");
        note.setWrapText(true);
        note.setMinHeight(Region.USE_PREF_SIZE);
        words.setHgap(24);
        words.setVgap(4);
        for (int column = 0; column < 2; column++) {
            ColumnConstraints half = new ColumnConstraints();
            half.setPercentWidth(50);
            words.getColumnConstraints().add(half);
        }
        ScrollPane scroller = new ScrollPane(words);
        scroller.setFitToWidth(true);
        scroller.setMaxHeight(MOST_HEIGHT);
        // At least about five rows, even when the page is short, before it scrolls.
        scroller.setMinHeight(LEAST_HEIGHT);
        scroller.getStyleClass().add("plain-scroll");
        dropdown.setContent(new VBox(6, note, allMastered, scroller));
        getChildren().add(dropdown);
    }

    /** Shows the words to work on in {@code deck}, or hides the section if the deck is empty. */
    void show(Deck deck) {
        List<Card> inDeck = cards.stream().filter(DecksPane.wordsIn(deck)).toList();
        List<Card> workOn = StudyBatch.wordsToWorkOn(cards, deck, size.get());
        setVisible(!inDeck.isEmpty());
        setManaged(!inDeck.isEmpty());
        dropdown.setText(Text.get("workingOn.title", workOn.size()));
        allMastered.setText(Text.get("workingOn.allMastered", deck.name()));
        allMastered.setVisible(workOn.isEmpty());
        allMastered.setManaged(workOn.isEmpty());
        words.getChildren().clear();
        // Down the first column, then the second, so they read in order: picked words first.
        int rows = (workOn.size() + 1) / 2;
        for (int i = 0; i < workOn.size(); i++) {
            words.add(row(workOn.get(i), deck), i / Math.max(rows, 1), i % Math.max(rows, 1));
        }
    }

    private static HBox row(Card card, Deck deck) {
        Label summary = new Label(card.summary());
        summary.setMinWidth(0);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label tag = new Label(card.label().displayName());
        tag.getStyleClass().addAll("mastery-label", "mastery-" + card.label().name().toLowerCase());
        tag.setMinWidth(Region.USE_PREF_SIZE);
        HBox row = new HBox(8, summary, spacer, tag);
        if (card.isPickedIn(deck)) {
            Label picked = new Label(Text.get("workingOn.picked"));
            picked.getStyleClass().add("app-search-kind");
            picked.setMinWidth(Region.USE_PREF_SIZE);
            row.getChildren().add(2, picked);
        }
        row.getStyleClass().add("working-on-row");
        return row;
    }
}
