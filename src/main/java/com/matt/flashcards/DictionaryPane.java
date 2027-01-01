package com.matt.flashcards;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TextField;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * The "Dictionary" tab: search the bundled JMdict dictionary by Japanese, reading, or English,
 * and add words to a deck by right-clicking them (one word, or several selected with Shift or
 * Ctrl). It is separate from the decks: the dictionary is for looking words up, the decks hold
 * the words being studied.
 */
class DictionaryPane extends VBox implements Searchable {

    /** Most results shown at once; more would be slow to scroll and not useful. */
    private static final int MAX_RESULTS = 200;

    private final WordBank wordBank;
    private final JapaneseSpeaker speaker;
    private JapaneseDictionary dictionary;

    private final Label subtitle = new Label();
    /** Whether the dictionary failed to load, so the subtitle says so in any language. */
    private boolean loadFailed;
    private final TextField searchField = new TextField();
    private final Label status = new Label();
    private final ListView<DictionaryEntry> results = new ListView<>();
    private final Label feedback = new Label();
    /** Clicking a similar word looks it up, the same as typing it. */
    private final SimilarWords similarWords = new SimilarWords(word -> searchField.setText(word));
    /** Finds similar words; made in the background once the dictionary has loaded. */
    private DistractorPicker picker;
    private final VBox loading;
    /** For each word the user has (word + reading), the names of the decks it is in. */
    private final Map<String, String> userDecksByWord = new HashMap<>();
    // Wait for a short pause in typing before searching all 219,000 words.
    private final PauseTransition searchDelay = new PauseTransition(Duration.millis(150));

    DictionaryPane(WordBank wordBank, CompletableFuture<JapaneseDictionary> loadingDictionary,
            JapaneseSpeaker speaker) {
        this.speaker = speaker;
        this.wordBank = wordBank;

        HBox title = PageTitle.of(NavMenu.Page.DICTIONARY, "deck-title");
        subtitle.getStyleClass().add("progress");
        showSubtitle();

        searchField.promptTextProperty().bind(Text.bind("dict.prompt"));
        searchField.setMaxWidth(520);
        searchField.setDisable(true);
        searchDelay.setOnFinished(event -> runSearch());
        searchField.textProperty().addListener((observable, oldText, newText) -> searchDelay.playFromStart());
        searchField.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                searchField.clear();
            }
        });

        status.getStyleClass().add("progress");
        results.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        results.setCellFactory(list -> new EntryCell());
        results.getStyleClass().add("word-list");
        results.setContextMenu(new ContextMenu());
        // JavaFX won't open an empty menu, so fill it in as the right-click arrives (a filter
        // runs before the list opens its menu), not when the menu is about to show.
        results.addEventFilter(ContextMenuEvent.CONTEXT_MENU_REQUESTED, event -> fillAddMenu());
        VBox.setVgrow(results, Priority.ALWAYS);
        // At least a few results stay in view when Similar words is open below them.
        results.setMinHeight(170);
        // Clicking one word shows the words that sound or look like it underneath.
        results.getSelectionModel().getSelectedItems().addListener(
                (ListChangeListener<DictionaryEntry>) change -> showSimilarWords());

        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setMaxSize(48, 48);
        Label loadingWords = new Label();
        loadingWords.textProperty().bind(Text.bind("dict.loadingWords"));
        loading = new VBox(12, spinner, loadingWords);
        loading.setAlignment(Pos.CENTER);
        VBox.setVgrow(loading, Priority.ALWAYS);
        results.setVisible(false);
        results.setManaged(false);

        Label credit = new Label();
        credit.textProperty().bind(Text.bind("dict.credit"));
        credit.getStyleClass().add("progress");

        HBox searchRow = new HBox(10, searchField, KanaInput.attach(searchField), InfoHint.forKey("dict.hint"));
        searchRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(searchField, Priority.ALWAYS);

        setSpacing(12);
        setPadding(new Insets(20));
        getChildren().addAll(title, subtitle, searchRow, status, loading, results, similarWords, feedback, credit);

        wordBank.cards().addListener((ListChangeListener<Card>) change -> {
            indexUserWords();
            results.refresh();
        });
        // Deck names appear in the "in First deck" notes, so renames and deletes matter too.
        wordBank.decks().addListener((ListChangeListener<Deck>) change -> {
            indexUserWords();
            results.refresh();
        });
        indexUserWords();
        // The results, their notes, and Similar words are written as they change, so write them again.
        Text.languageProperty().addListener((observable, oldLanguage, newLanguage) -> {
            showSubtitle();
            indexUserWords();
            runSearch();
            results.refresh();
            showSimilarWords();
        });

        loadingDictionary.whenComplete((loaded, error) -> Platform.runLater(() -> {
            if (error != null) {
                showLoadingProblem();
            } else {
                showDictionary(loaded);
            }
        }));
    }

    @Override
    public void focusSearch() {
        searchField.requestFocus();
        searchField.selectAll();
    }

    private void showDictionary(JapaneseDictionary loaded) {
        dictionary = loaded;
        showSubtitle();
        getChildren().remove(loading);
        results.setVisible(true);
        results.setManaged(true);
        searchField.setDisable(false);
        runSearch();
        CompletableFuture.supplyAsync(() -> new DistractorPicker(loaded.forQuiz()))
                .thenAccept(ready -> Platform.runLater(() -> {
                    picker = ready;
                    showSimilarWords();
                }));
    }

    /** Shows Similar words for the one selected result, or hides it if none (or several) are selected. */
    private void showSimilarWords() {
        List<DictionaryEntry> selected = results.getSelectionModel().getSelectedItems();
        if (picker == null || selected.size() != 1) {
            similarWords.hide();
            return;
        }
        similarWords.show(selected.getFirst(), picker);
    }

    private void showLoadingProblem() {
        getChildren().remove(loading);
        loadFailed = true;
        showSubtitle();
        subtitle.getStyleClass().setAll("label", "error");
    }

    /** Under the title: loading, how many words there are, or that the dictionary couldn't be loaded. */
    private void showSubtitle() {
        subtitle.setText(loadFailed ? Text.get("dict.loadProblem")
                : dictionary == null ? Text.get("dict.loading")
                : Text.get("dict.subtitle", dictionary.size()));
    }

    private void runSearch() {
        if (dictionary == null) {
            return;
        }
        String query = searchField.getText().strip();
        if (query.isEmpty()) {
            results.getItems().clear();
            results.setPlaceholder(new Label(Text.get("dict.empty")));
            status.setText("");
            return;
        }
        JapaneseDictionary.SearchResult found = dictionary.searchAllowingRomaji(query, MAX_RESULTS);
        results.getItems().setAll(found.shown());
        results.scrollTo(0);
        results.setPlaceholder(new Label(Text.get("dict.noMatch", query)));
        String matches = found.totalMatches() > found.shown().size()
                ? Text.get("dict.showingBest", found.shown().size(), found.totalMatches())
                : Text.count("dict.matches", found.totalMatches());
        // Say when romaji was read as kana, so it's clear why Japanese words came up.
        status.setText(found.readAs().isEmpty() || found.totalMatches() == 0 ? matches
                : Text.get("dict.readAs", found.readAs(), matches));
        feedback.setText("");
    }

    /** Builds the right-click menu: "Add … to" with one item per deck. */
    private void fillAddMenu() {
        AddToDeckMenu.fill(results.getContextMenu(), List.copyOf(results.getSelectionModel().getSelectedItems()),
                wordBank, feedback);
    }

    /** Remembers which decks each of the user's words is in, for the "in First deck" notes. */
    private void indexUserWords() {
        userDecksByWord.clear();
        for (Card card : wordBank.cards()) {
            List<String> names = wordBank.decks().stream().filter(card::isIn).map(Deck::name).toList();
            userDecksByWord.put(key(card.word(), card.reading()),
                    names.isEmpty() ? Text.get("dict.inYourWords") : Text.get("dict.inDecks", String.join(", ", names)));
        }
    }

    private static String key(String word, String reading) {
        return word + "\u0000" + reading;
    }

    /** One dictionary word: the word and reading, a note if the user has it, and its meaning. */
    private class EntryCell extends ListCell<DictionaryEntry> {

        private final Label word = new Label();
        private final Label reading = new Label();
        private final Label inDeck = new Label();
        private final Label meaning = new Label();
        private final VBox box;

        EntryCell() {
            word.getStyleClass().add("dictionary-word");
            reading.getStyleClass().add("progress");
            inDeck.getStyleClass().add("progress");
            meaning.setWrapText(true);
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            Button listen = ListenButton.of(speaker, () -> getItem() == null ? ""
                    : ListenButton.speakable(getItem().written(), getItem().reading()));
            HBox top = new HBox(10, word, reading, listen, spacer, inDeck);
            top.setAlignment(Pos.BASELINE_LEFT);
            box = new VBox(2, top, meaning);
        }

        @Override
        protected void updateItem(DictionaryEntry entry, boolean empty) {
            super.updateItem(entry, empty);
            setText(null);
            if (empty || entry == null) {
                setGraphic(null);
                return;
            }
            word.setText(entry.written());
            reading.setText(entry.readingIfDifferent());
            meaning.setText(entry.meaning());
            String note = userDecksByWord.get(key(entry.written(), entry.readingIfDifferent()));
            inDeck.setText(note == null ? "" : note);
            setShown(inDeck, note != null);
            setGraphic(box);
        }
    }

    private static void setShown(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }
}
