package com.matt.flashcards;

import java.util.List;
import java.util.function.Consumer;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;

/**
 * The rounded "Where do you want to go?" bar in the top bar, like a music app's search: as the
 * user types, a list under it shows the pages and decks that match ({@link AppSearch}). Clicking
 * one opens it; Enter opens the one chosen with ↑ and ↓, or else the first.
 */
class SearchBar extends HBox {

    private static final int MAX_WIDTH = 480;
    /** How tall one result is, and how many show before the list scrolls. */
    private static final int ROW_HEIGHT = 52;
    private static final int MOST_ROWS_SHOWN = 8;

    private final TextField field = new TextField();
    private final ListView<AppSearch.Result> list = new ListView<>();
    private final Popup popup = new Popup();
    private final WordBank wordBank;
    private final Consumer<AppSearch.Result> open;

    /** @param open opens a page or deck that was found */
    SearchBar(WordBank wordBank, Consumer<AppSearch.Result> open) {
        this.wordBank = wordBank;
        this.open = open;

        Label icon = new Label("🔍");
        icon.getStyleClass().add("app-search-icon");
        field.promptTextProperty().bind(Text.bind("search.prompt"));
        field.getStyleClass().add("app-search-field");
        HBox.setHgrow(field, Priority.ALWAYS);
        getStyleClass().add("app-search");
        setAlignment(Pos.CENTER_LEFT);
        setSpacing(8);
        setMaxWidth(MAX_WIDTH);
        setPrefWidth(MAX_WIDTH);
        getChildren().addAll(icon, field);

        list.getStyleClass().addAll("word-list", "app-search-results");
        list.setCellFactory(view -> new ResultCell());
        list.setFixedCellSize(ROW_HEIGHT);
        Label noMatch = new Label();
        noMatch.textProperty().bind(Text.bind("search.none"));
        list.setPlaceholder(noMatch);
        list.setOnMouseClicked(event -> openSelected());
        popup.getContent().add(list);
        popup.setAutoHide(true);

        field.textProperty().addListener((observable, oldText, newText) -> showResults());
        field.addEventFilter(KeyEvent.KEY_PRESSED, this::handleKey);
        list.addEventFilter(KeyEvent.KEY_PRESSED, this::handleKey);
    }

    private void showResults() {
        String query = field.getText().strip();
        if (query.isEmpty()) {
            popup.hide();
            return;
        }
        List<AppSearch.Result> results = AppSearch.find(query, wordBank.cards(), wordBank.decks());
        list.getItems().setAll(results);
        list.getSelectionModel().clearSelection();
        // Each search starts at its first result, with the list just tall enough for them.
        list.scrollTo(0);
        list.setPrefWidth(Math.max(getWidth(), MAX_WIDTH));
        list.setPrefHeight(Math.clamp(results.size(), 1, MOST_ROWS_SHOWN) * ROW_HEIGHT + 4);
        if (popup.isShowing()) {
            popup.sizeToScene();
        } else if (getScene() != null) {
            Bounds bounds = localToScreen(getBoundsInLocal());
            popup.show(this, bounds.getMinX(), bounds.getMaxY() + 4);
        }
    }

    private void handleKey(KeyEvent event) {
        int count = list.getItems().size();
        int selected = list.getSelectionModel().getSelectedIndex();
        switch (event.getCode()) {
            case DOWN -> {
                if (popup.isShowing() && count > 0) {
                    list.getSelectionModel().select((selected + 1) % count);
                    list.scrollTo(list.getSelectionModel().getSelectedIndex());
                    event.consume();
                }
            }
            case UP -> {
                if (popup.isShowing() && count > 0) {
                    list.getSelectionModel().select(selected <= 0 ? count - 1 : selected - 1);
                    list.scrollTo(list.getSelectionModel().getSelectedIndex());
                    event.consume();
                }
            }
            case ENTER -> {
                if (selected < 0 && count > 0) {
                    list.getSelectionModel().select(0);
                }
                openSelected();
                event.consume();
            }
            case ESCAPE -> {
                popup.hide();
                event.consume();
            }
            default -> {
                // Typing goes on in the search bar.
            }
        }
    }

    /** Empties the bar and closes its list, so a half-typed search doesn't follow the user to another page. */
    void clear() {
        popup.hide();
        field.clear();
    }

    private void openSelected() {
        AppSearch.Result result = list.getSelectionModel().getSelectedItem();
        if (result == null) {
            return;
        }
        // Close the list and clear the bar, ready for the next search.
        popup.hide();
        field.clear();
        open.accept(result);
    }

    /** One result: what it is on the left, then its name and a few words about it. */
    private static class ResultCell extends ListCell<AppSearch.Result> {

        ResultCell() {
            // As wide as the list and no wider, so long names end in "…" instead of scrolling sideways.
            setPrefWidth(0);
        }

        @Override
        protected void updateItem(AppSearch.Result result, boolean empty) {
            super.updateItem(result, empty);
            if (empty || result == null) {
                setText(null);
                setGraphic(null);
                return;
            }
            Label kind = new Label(result.kind().label());
            kind.getStyleClass().add("app-search-kind");
            kind.setMinWidth(Region.USE_PREF_SIZE);
            kind.setPrefWidth(56);
            Label title = new Label(result.title());
            title.getStyleClass().add("app-search-title");
            title.setMinWidth(0);
            Label detail = new Label(result.detail());
            detail.getStyleClass().add("page-button-purpose");
            detail.setMinWidth(0);
            HBox row = new HBox(12, kind, new VBox(1, title, detail));
            row.setAlignment(Pos.CENTER_LEFT);
            setText(null);
            setGraphic(row);
        }
    }
}
