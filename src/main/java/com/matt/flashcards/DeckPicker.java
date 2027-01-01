package com.matt.flashcards;

import java.util.ArrayList;
import java.util.List;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListCell;

/**
 * A dropdown for choosing "All words" or one of the user's decks. It stays in step with the decks
 * as they are created, renamed, and deleted, falling back to All words if the chosen deck is
 * deleted.
 */
class DeckPicker extends ComboBox<Deck> {

    private final ObservableList<Deck> decks;
    private Runnable onDeckChanged = () -> { };

    DeckPicker(ObservableList<Deck> decks) {
        this.decks = decks;
        setCellFactory(list -> new DeckCell());
        setButtonCell(new DeckCell());
        // "All words" is named in the chosen language; new cells draw the names again in it.
        Text.languageProperty().addListener((observable, oldLanguage, newLanguage) -> {
            setCellFactory(list -> new DeckCell());
            setButtonCell(new DeckCell());
        });
        sync();
        decks.addListener((ListChangeListener<Deck>) change -> sync());
        valueProperty().addListener((observable, oldDeck, newDeck) -> {
            // Renaming a deck replaces it with a copy that has the same id; that is not a change.
            if (newDeck != null && (oldDeck == null || !newDeck.id().equals(oldDeck.id()))) {
                onDeckChanged.run();
            }
        });
    }

    /** Runs {@code action} whenever the user (or a deleted deck) changes which deck is chosen. */
    void setOnDeckChanged(Runnable action) {
        onDeckChanged = action;
    }

    Deck selectedDeck() {
        Deck selected = getValue();
        return selected == null ? DecksPane.ALL_WORDS : selected;
    }

    private void sync() {
        String selectedId = selectedDeck().id();
        List<Deck> choices = new ArrayList<>();
        choices.add(DecksPane.ALL_WORDS);
        choices.addAll(decks);
        getItems().setAll(choices);
        setValue(choices.stream()
                .filter(deck -> deck.id().equals(selectedId))
                .findFirst()
                .orElse(DecksPane.ALL_WORDS));
    }

    /** One deck's name in the list or the closed dropdown, read each time it is drawn. */
    private static class DeckCell extends ListCell<Deck> {

        @Override
        protected void updateItem(Deck deck, boolean empty) {
            super.updateItem(deck, empty);
            setText(empty || deck == null ? null : deck.name());
        }
    }
}
