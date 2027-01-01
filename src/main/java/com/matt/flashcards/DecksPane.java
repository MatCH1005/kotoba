package com.matt.flashcards;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

/**
 * The "Decks" tab: a sidebar listing the user's decks, and on the right the selected deck's words
 * with a form for adding more.
 */
class DecksPane extends BorderPane implements Searchable {

    /** Stands for "every word" in deck pickers; it is never saved. */
    static final Deck ALL_WORDS = new Deck(Deck.ALL_WORDS_ID, "All words");

    private final WordBank wordBank;
    private final JapaneseSpeaker speaker;
    private final ObservableList<Card> cards;
    private final ObservableList<Deck> decks;
    /** In All words, which deck a new word goes into, so every word belongs to a deck. */
    private final ComboBox<Deck> addToPicker = new ComboBox<>();
    private final Label addToLabel = Text.label("decks.addTo");

    private final ObservableList<Deck> sidebarItems = FXCollections.observableArrayList();
    private final ListView<Deck> sidebar = new ListView<>(sidebarItems);
    private final FilteredList<Card> visibleCards;
    private final ListView<Card> wordList;

    private final Button newDeckButton = button("decks.newDeck");
    private final AppSettings settings;
    /** The deck's words to work on, above its full word list. */
    private final WorkingOnSection workingOn;
    /** The deck list's usual width (also the narrowest it can be dragged to), and the widest. */
    private static final double LIST_WIDTH = 220;
    private static final double WIDEST_LIST = 520;
    private static final String LIST_WIDTH_SETTING = "decksListWidth";
    /** Adds a ready-made deck, such as Beginner essentials, instead of typing every word. */
    private final Button starterDeckButton = button("decks.starterDeck");
    /** Makes a new deck from a CSV file or an Anki deck (.apkg), such as a shared JLPT deck. */
    private final Button importWordsButton = button("decks.importWords");
    private final PastePanel pastePanel = new PastePanel(this::previewPastedWords, this::closePastePanel);
    private final InlineNameEditor newDeckEditor =
            new InlineNameEditor("decks.create", this::createDeck, this::closeNewDeckEditor);
    private final Label deckTitle = new Label();
    private final Button renameDeckButton = button("decks.rename");
    private final Button deleteDeckButton = button("decks.deleteDeck");
    private final HBox deckHeader;
    private final InlineNameEditor renameEditor =
            new InlineNameEditor("common.save", this::renameSelectedDeck, this::closeRenameEditor);
    private final ConfirmBar deckConfirm = new ConfirmBar();
    private final ConfirmBar wordConfirm = new ConfirmBar();
    private final Label formTitle = new Label();
    private final TextField wordField = field("decks.prompt.word");
    private final TextField readingField = field("decks.prompt.reading");
    private final TextField meaningField = field("decks.prompt.meaning");
    private final TextField exampleField = field("decks.prompt.example");
    private final Button addWordButton = button("decks.addWordButton");
    private final Label feedback = new Label();
    private final TextField searchField = new TextField();
    private final VBox addWordSection;
    private final ImportPanel importPanel;
    private final LabelBreakdownBar progressBar = new LabelBreakdownBar();
    private final Label progressLabel = new Label();

    /** The card whose row is showing text boxes for editing, or null if none is. */
    private Card editingCard;
    /** The text boxes on screen for the card being edited; clicks outside them cancel the edit. */
    private Node editingRow;
    /** Set when editing starts, so the row puts the cursor in its first box once it appears. */
    private boolean focusEditingRow;

    DecksPane(WordBank wordBank, JapaneseSpeaker speaker, AppSettings settings) {
        this.settings = settings;
        workingOn = new WorkingOnSection(wordBank.cards(), settings.wordsToWorkOnProperty());
        settings.wordsToWorkOnProperty().addListener((observable, oldSize, newSize) -> workingOn.show(selectedDeck()));
        this.speaker = speaker;
        this.wordBank = wordBank;
        this.cards = wordBank.cards();
        this.decks = wordBank.decks();
        visibleCards = new FilteredList<>(cards);

        setLeft(buildSidebar());

        deckTitle.getStyleClass().add("deck-title");
        renameDeckButton.setOnAction(event -> openRenameEditor());
        deleteDeckButton.setOnAction(event -> deleteSelectedDeck());
        Region headerSpacer = new Region();
        HBox.setHgrow(headerSpacer, Priority.ALWAYS);
        deckHeader = new HBox(
                12, deckTitle, headerSpacer, renameDeckButton, deleteDeckButton);
        deckHeader.setAlignment(Pos.CENTER_LEFT);
        renameEditor.setMaxWidth(420);
        setShown(renameEditor, false);

        formTitle.getStyleClass().add("section-title");

        Button addButton = button("decks.addWord");
        addButton.getStyleClass().add("primary");
        addButton.setOnAction(event -> addCard());
        for (TextField textField : List.of(wordField, readingField, meaningField, exampleField)) {
            textField.setOnAction(event -> addCard());
        }
        Button cancelAddButton = button("common.cancel");
        cancelAddButton.setOnAction(event -> closeAddForm());
        // The buttons sit beside the title rather than on a row of their own, to keep the form short.
        Region titleSpacer = new Region();
        HBox.setHgrow(titleSpacer, Priority.ALWAYS);
        HBox titleRow = new HBox(12, formTitle, titleSpacer, addButton, cancelAddButton);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        addWordSection = new VBox(10, titleRow, buildForm());
        setShown(addWordSection, false);
        // The form stays out of the way until the user asks to add a word.
        addWordButton.setOnAction(event -> openAddForm());
        // Import sits beside + Add word: both put words into the open deck (or, from All words, a new one),
        // and both step aside while a form is open.
        importWordsButton.visibleProperty().bind(addWordButton.visibleProperty());
        importWordsButton.managedProperty().bind(addWordButton.managedProperty());
        HBox feedbackRow = new HBox(12, addWordButton, importWordsButton, feedback);
        feedbackRow.getStyleClass().add("action-row");
        // While the form is open the row has no button, so it only takes space for a message.
        feedbackRow.visibleProperty().bind(addWordButton.visibleProperty().or(feedback.textProperty().isNotEmpty()));
        feedbackRow.managedProperty().bind(feedbackRow.visibleProperty());

        importPanel = new ImportPanel(() -> cards, this::closeImportPanel);
        setShown(importPanel, false);
        setShown(pastePanel, false);

        wordList = new ListView<>(visibleCards);
        wordList.setCellFactory(list -> new WordCell());
        wordList.getStyleClass().add("word-list");
        // Shift-click selects a range and Ctrl-click picks individual words, like in File Explorer.
        wordList.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        wordList.setOnKeyPressed(event -> {
            // While a row is being edited, keys belong to its text boxes; Backspace must only
            // erase a letter there, never delete words.
            if (editingCard != null) {
                return;
            }
            if (event.getCode() == KeyCode.DELETE || event.getCode() == KeyCode.BACK_SPACE) {
                deleteSelectedCards();
            } else if (event.getCode() == KeyCode.ENTER) {
                editSelectedCard();
            }
        });
        VBox.setVgrow(wordList, Priority.ALWAYS);
        // Right-click → Work on this word. The menu is filled as the right-click arrives, since
        // JavaFX never opens an empty menu.
        ContextMenu wordMenu = new ContextMenu();
        wordList.setContextMenu(wordMenu);
        wordList.addEventFilter(ContextMenuEvent.CONTEXT_MENU_REQUESTED, event -> fillWordMenu(wordMenu));

        ObservableList<Integer> selectedIndices = wordList.getSelectionModel().getSelectedIndices();
        Button editWordButton = button("decks.editWord");
        editWordButton.disableProperty().bind(Bindings.size(selectedIndices).isNotEqualTo(1));
        editWordButton.setOnAction(event -> editSelectedCard());
        editWordButton.setMinWidth(Region.USE_PREF_SIZE);
        Button deleteWordsButton = new Button();
        deleteWordsButton.textProperty().bind(Bindings.createStringBinding(
                // "Delete selected word" until several are selected (it is grayed out with none).
                () -> selectedIndices.size() > 1
                        ? Text.get("decks.deleteSelected.other", selectedIndices.size())
                        : Text.get("decks.deleteSelected.one"),
                selectedIndices, Text.languageProperty()));
        deleteWordsButton.disableProperty().bind(Bindings.isEmpty(selectedIndices));
        deleteWordsButton.setOnAction(event -> deleteSelectedCards());
        selectedIndices.addListener((ListChangeListener<Integer>) change -> wordConfirm.hide());

        deleteWordsButton.setMinWidth(Region.USE_PREF_SIZE);
        HBox wordActions = new HBox(12, editWordButton, deleteWordsButton, InfoHint.forKey("decks.hint"));
        wordActions.setAlignment(Pos.CENTER_LEFT);

        progressLabel.getStyleClass().add("progress");
        VBox progressSummary = new VBox(6, progressBar, progressLabel);

        searchField.promptTextProperty().bind(Text.bind("decks.search"));
        searchField.setMaxWidth(360);
        searchField.textProperty().addListener((observable, oldText, newText) -> applyFilter());
        searchField.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                searchField.clear();
                wordList.requestFocus();
            }
        });
        VBox content = new VBox(12, deckHeader, progressSummary, renameEditor, deckConfirm, workingOn,
                addWordSection, importPanel, pastePanel, feedbackRow, withKanaSwitch(searchField), wordList, wordConfirm,
                wordActions);
        content.setPadding(new Insets(20));
        setCenter(content);

        syncSidebar();
        decks.addListener((ListChangeListener<Deck>) change -> {
            syncSidebar();
            // Word rows in All words show deck names, which change when a deck is renamed.
            wordList.refresh();
        });
        // Word counts in the sidebar change whenever words are added or deleted.
        cards.addListener((ListChangeListener<Card>) change -> {
            sidebar.refresh();
            updateProgressSummary();
            workingOn.show(selectedDeck());
        });
        sidebar.getSelectionModel().selectedItemProperty().addListener(
                (observable, oldDeck, newDeck) -> showDeck(newDeck == null ? ALL_WORDS : newDeck));
        // All words is already selected by syncSidebar, so the listener above has not run yet.
        showDeck(selectedDeck());
        // What is written as the deck changes (its title, counts, and rows) is written again in a new language.
        Text.languageProperty().addListener((observable, oldLanguage, newLanguage) -> {
            showDeckText(selectedDeck());
            applyFilter();
            updateProgressSummary();
            workingOn.show(selectedDeck());
            sidebar.refresh();
            wordList.refresh();
            feedback.setText("");
        });

        // While a word is being edited, clicking anywhere else cancels the edit, and so does
        // leaving the Decks page.
        addEventFilter(MouseEvent.MOUSE_PRESSED, this::cancelEditingIfClickedOutside);
        visibleProperty().addListener((observable, wasVisible, isVisible) -> {
            if (!isVisible && editingCard != null) {
                cancelEditing();
            }
        });
    }

    /** Which cards belong in a view of {@code deck}; {@link #ALL_WORDS} matches every card. */
    static Predicate<Card> wordsIn(Deck deck) {
        return deck.equals(ALL_WORDS) ? card -> true : card -> card.isIn(deck);
    }

    private Node buildSidebar() {
        HBox title = PageTitle.of(NavMenu.Page.DECKS, "section-title");

        sidebar.setCellFactory(list -> new SidebarCell());
        VBox.setVgrow(sidebar, Priority.ALWAYS);

        newDeckButton.getStyleClass().add("primary");
        newDeckButton.setMaxWidth(Double.MAX_VALUE);
        newDeckButton.setOnAction(event -> openNewDeckEditor());
        setShown(newDeckEditor, false);

        starterDeckButton.setMaxWidth(Double.MAX_VALUE);
        ContextMenu starterMenu = new ContextMenu();
        starterDeckButton.setOnAction(event -> {
            fillStarterMenu(starterMenu);
            starterMenu.show(starterDeckButton, Side.TOP, 0, 0);
        });
        // One Import button for every way in: a file, or a word list pasted from anywhere.
        MenuItem fromFile = menuItem("decks.fromFile");
        fromFile.setOnAction(event -> chooseImportFile());
        MenuItem pasteList = menuItem("decks.pasteList");
        pasteList.setOnAction(event -> openPastePanel());
        ContextMenu importMenu = new ContextMenu(fromFile, pasteList);
        importWordsButton.setOnAction(event -> importMenu.show(importWordsButton, Side.BOTTOM, 0, 0));
        VBox box = new VBox(12, title, sidebar, newDeckButton, starterDeckButton, newDeckEditor);
        box.getStyleClass().add("sidebar");
        box.setMinWidth(LIST_WIDTH);
        box.setPrefWidth(Math.clamp(settings.number(LIST_WIDTH_SETTING, LIST_WIDTH), LIST_WIDTH, WIDEST_LIST));

        // A thin handle on the list's right edge: drag it to make room for long deck names.
        Region handle = new Region();
        handle.getStyleClass().add("list-resize-handle");
        handle.setCursor(Cursor.H_RESIZE);
        Tooltip.install(handle, Text.tooltip("decks.dragHandle"));
        double[] dragStart = new double[2];
        handle.setOnMousePressed(event -> {
            dragStart[0] = event.getScreenX();
            dragStart[1] = box.getWidth();
        });
        handle.setOnMouseDragged(event -> box.setPrefWidth(
                Math.clamp(dragStart[1] + event.getScreenX() - dragStart[0], LIST_WIDTH, WIDEST_LIST)));
        handle.setOnMouseReleased(event -> settings.setNumber(LIST_WIDTH_SETTING, box.getPrefWidth()));
        return new HBox(box, handle);
    }

    private GridPane buildForm() {
        GridPane form = new GridPane();
        form.setHgap(12);
        form.setVgap(8);
        // Two fields to a row, so the open form leaves room for the deck's word list below it.
        for (int pair = 0; pair < 2; pair++) {
            ColumnConstraints labelColumn = new ColumnConstraints();
            labelColumn.setMinWidth(Region.USE_PREF_SIZE);
            ColumnConstraints fieldColumn = new ColumnConstraints();
            fieldColumn.setHgrow(Priority.ALWAYS);
            form.getColumnConstraints().addAll(labelColumn, fieldColumn);
        }
        addToPicker.setItems(decks);
        addToPicker.promptTextProperty().bind(Text.bind("decks.noDecksYet"));
        addToPicker.setCellFactory(list -> new DeckNameCell());
        addToPicker.setButtonCell(new DeckNameCell());
        form.addRow(0, addToLabel, addToPicker);
        form.addRow(1, Text.label("decks.field.word"), withKanaSwitch(wordField),
                Text.label("decks.field.reading"), withKanaSwitch(readingField));
        form.addRow(2, Text.label("decks.field.meaning"), meaningField, Text.label("decks.field.example"),
                exampleField);
        return form;
    }

    /** Lists the starter decks with their word counts; picking one adds it and opens it. */
    private void fillStarterMenu(ContextMenu menu) {
        menu.getItems().clear();
        List<StarterDeck> starters;
        try {
            starters = StarterDeck.loadAll();
        } catch (IOException e) {
            MenuItem broken = new MenuItem(Text.get("decks.starterBroken"));
            broken.setDisable(true);
            menu.getItems().add(broken);
            return;
        }
        for (StarterDeck starter : starters) {
            MenuItem item = new MenuItem(Text.get("decks.starterItem", starter.name(),
                    Text.count("count.words", starter.words().size())));
            item.setOnAction(event -> addStarterDeck(starter));
            menu.getItems().add(item);
        }
    }

    private void addStarterDeck(StarterDeck starter) {
        WordBank.DeckAddResult result = wordBank.addStarterDeck(starter);
        if (!result.saved()) {
            showFeedback(Text.get("decks.starterNotSaved"), false);
            return;
        }
        openDeck(result.deck());
        showFeedback(result.alreadyHad() > 0
                ? Text.get("decks.starterAddedWithHad", starter.name(), wordCount(result.newWords()),
                        wordCount(result.alreadyHad()))
                : Text.get("decks.starterAdded", starter.name(), wordCount(result.newWords())), true);
    }

    private Deck selectedDeck() {
        Deck selected = sidebar.getSelectionModel().getSelectedItem();
        return selected == null ? ALL_WORDS : selected;
    }

    /** Selects {@code deck} in the deck list and shows its words, such as when Home opens it. */
    void openDeck(Deck deck) {
        sidebarItems.stream()
                .filter(item -> item.id().equals(deck.id()))
                .findFirst()
                .ifPresent(item -> sidebar.getSelectionModel().select(item));
    }

    /** Rebuilds the sidebar from the decks, keeping the same deck selected if it still exists. */
    private void syncSidebar() {
        String selectedId = selectedDeck().id();
        List<Deck> items = new ArrayList<>();
        items.add(ALL_WORDS);
        items.addAll(decks);
        sidebarItems.setAll(items);
        Deck stillThere = items.stream()
                .filter(deck -> deck.id().equals(selectedId))
                .findFirst()
                .orElse(ALL_WORDS);
        sidebar.getSelectionModel().select(stillThere);
    }

    private void showDeck(Deck deck) {
        // An edit started in the previous deck's list no longer applies.
        editingCard = null;
        editingRow = null;
        boolean allWords = deck.equals(ALL_WORDS);
        // Searching is per deck, so a new deck starts with the full list.
        searchField.clear();
        applyFilter();
        showDeckText(deck);
        updateProgressSummary();
        workingOn.show(deck);
        if (!allWords) {
            RecentlyUsed.opened(settings, deck);
        }
        renameDeckButton.setVisible(!allWords);
        deleteDeckButton.setVisible(!allWords);
        setShown(addToLabel, allWords);
        setShown(addToPicker, allWords);
        if (allWords && addToPicker.getValue() == null && !decks.isEmpty()) {
            addToPicker.setValue(decks.getFirst());
        }
        wordList.getSelectionModel().clearSelection();
        // Rows show deck names only in All words.
        wordList.refresh();
        feedback.setText("");
        // A rename, delete, or import that was started for the previous deck no longer applies.
        closeRenameEditor();
        closeImportPanel();
        closeAddForm();
        deckConfirm.hide();
        wordConfirm.hide();
    }

    /** The deck's title and the add-word form's title, which name the deck. */
    private void showDeckText(Deck deck) {
        deckTitle.setText(deck.name());
        formTitle.setText(deck.equals(ALL_WORDS) ? Text.get("decks.addAWord") : Text.get("decks.addAWordTo", deck.name()));
    }

    @Override
    public void focusSearch() {
        searchField.requestFocus();
        searchField.selectAll();
    }

    /** Shows the selected deck's words that match the search box, with a fitting empty message. */
    private void applyFilter() {
        Deck deck = selectedDeck();
        String query = searchField.getText().strip();
        visibleCards.setPredicate(wordsIn(deck).and(WordSearch.matching(query)));
        String emptyMessage;
        if (!query.isEmpty()) {
            emptyMessage = Text.get("decks.noMatch", deck.name(), query);
        } else if (deck.equals(ALL_WORDS)) {
            emptyMessage = Text.get("decks.empty");
        } else {
            emptyMessage = Text.get("decks.emptyIn", deck.name());
        }
        wordList.setPlaceholder(new Label(emptyMessage));
    }

    private void openNewDeckEditor() {
        setShown(newDeckButton, false);
        setShown(starterDeckButton, false);
        setShown(newDeckEditor, true);
        newDeckEditor.start("");
    }

    private void closeNewDeckEditor() {
        setShown(newDeckEditor, false);
        setShown(newDeckButton, true);
        setShown(starterDeckButton, true);
    }

    /** Creates a deck and selects it; returns an error message if the name can't be used. */
    private String createDeck(String name) {
        try {
            Deck deck = wordBank.createDeck(name);
            sidebar.getSelectionModel().select(deck);
            showFeedback(Text.get("decks.created", deck.name()), true);
            return null;
        } catch (IllegalArgumentException e) {
            return e.getMessage();
        }
    }

    private void openRenameEditor() {
        deckConfirm.hide();
        setShown(deckHeader, false);
        setShown(renameEditor, true);
        renameEditor.start(selectedDeck().name());
    }

    private void closeRenameEditor() {
        setShown(renameEditor, false);
        setShown(deckHeader, true);
    }

    /** Renames the selected deck; returns an error message if the name can't be used. */
    private String renameSelectedDeck(String name) {
        try {
            Deck renamed = wordBank.renameDeck(selectedDeck(), name);
            showFeedback(Text.get("decks.renamed", renamed.name()), true);
            return null;
        } catch (IllegalArgumentException e) {
            return e.getMessage();
        }
    }

    /**
     * Imports a word list (CSV, Excel, or text) or an Anki deck as a new deck named after it, after
     * a preview where the user says which column is the word, reading, meaning, and example.
     */
    private void chooseImportFile() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(Text.get("decks.chooserTitle"));
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter(Text.get("decks.chooserLists"),
                        "*.csv", "*.xlsx", "*.txt", "*.tsv", "*.apkg"),
                new FileChooser.ExtensionFilter(Text.get("decks.chooserAll"), "*.*"));
        File file = chooser.showOpenDialog(getScene().getWindow());
        if (file == null) {
            return;
        }
        String fileName = file.getName().toLowerCase();
        if (fileName.endsWith(".apkg")) {
            importAnkiFile(file);
        } else if (fileName.endsWith(".xls")) {
            showFeedback(Text.get("decks.oldExcel", file.getName()), false);
        } else {
            importWordListFile(file);
        }
    }

    /**
     * Imports a word list file: an Excel workbook's first sheet, a text file (one word per line,
     * or tab-separated, as Quizlet and Anki export them), or a CSV file.
     */
    private void importWordListFile(File file) {
        String fileName = file.getName().toLowerCase();
        List<List<String>> rows;
        try {
            if (fileName.endsWith(".xlsx")) {
                rows = ExcelSheet.readFirstSheet(file.toPath());
            } else if (fileName.endsWith(".txt") || fileName.endsWith(".tsv")) {
                rows = PastedWords.read(Files.readString(file.toPath(), StandardCharsets.UTF_8).replace("﻿", ""));
            } else {
                rows = CsvParser.readFile(file.toPath());
            }
        } catch (IOException e) {
            showFeedback(Text.get("decks.couldNotRead", file.getName(), e.getMessage()), false);
            return;
        }
        if (rows.isEmpty()) {
            showFeedback(Text.get("decks.noWordsInFile", file.getName()), false);
            return;
        }
        String name = file.getName().replaceFirst("(?i)\\.(csv|xlsx|txt|tsv)$", "");
        Deck target = deckToImportInto(name);
        importPanel.startCsv(importHeading(file.getName(), target), rows, target,
                words -> importAsDeck(file.getName(), target, words));
    }

    private void importAnkiFile(File file) {
        AnkiDeck anki;
        try {
            anki = AnkiDeck.read(file.toPath());
        } catch (IOException e) {
            showFeedback(Text.get("decks.couldNotRead", file.getName(), e.getMessage()), false);
            return;
        }
        if (anki.notes().isEmpty()) {
            showFeedback(Text.get("decks.noWordsInFile", file.getName()), false);
            return;
        }
        Deck target = deckToImportInto(anki.name());
        importPanel.startAnki(anki, importHeading(Text.get("decks.ankiSource", anki.name()), target), target,
                words -> importAsDeck(anki.name(), target, words));
    }

    /**
     * The deck an import goes into, and shows the import preview: the deck that's open, or, from
     * All words, a new deck called {@code name}. Importing the same file again from All words fills
     * in the deck made last time instead of making a second one; a new deck is only created once
     * the user clicks Import.
     */
    private Deck deckToImportInto(String name) {
        Deck open = selectedDeck();
        Deck target = open.equals(ALL_WORDS) ? wordBank.deckNamed(name).orElseGet(() -> Deck.named(name)) : open;
        deckConfirm.hide();
        closeAddForm();
        feedback.setText("");
        setShown(addWordButton, false);
        setShown(pastePanel, false);
        setShown(importPanel, true);
        return target;
    }

    /** Opens the box for pasting a word list, in place of the other forms. */
    private void openPastePanel() {
        closeAddForm();
        setShown(importPanel, false);
        setShown(addWordButton, false);
        feedback.setText("");
        setShown(pastePanel, true);
        // Out of the way while pasting, like while adding a word, to leave room for the box.
        setShown(workingOn, false);
        // A new deck's name is only asked for from All words; otherwise the words go into the open deck.
        Deck open = selectedDeck();
        pastePanel.open(open.equals(ALL_WORDS) ? null : open.name());
    }

    /** Shows the pasted words in the import preview, for the open deck or a new one called {@code name}. */
    private void previewPastedWords(String name, List<List<String>> rows) {
        Deck target = deckToImportInto(name);
        String pastedWords = Text.get("decks.pastedSource");
        importPanel.startCsv(importHeading(pastedWords, target), rows, target,
                words -> importAsDeck(pastedWords, target, words));
    }

    /** The import preview's heading: "Import words.xlsx into First deck", or "… as a new deck: words". */
    private String importHeading(String what, Deck target) {
        return decks.contains(target) ? Text.get("decks.importInto", what, target.name())
                : Text.get("decks.importAsNew", what, target.name());
    }

    private void closePastePanel() {
        setShown(pastePanel, false);
        setShown(addWordButton, !addWordSection.isVisible());
        workingOn.show(selectedDeck());
    }

    private void importAsDeck(String sourceName, Deck target, List<Card> words) {
        WordBank.DeckAddResult result = wordBank.addAsDeck(target, words);
        if (!result.saved()) {
            showFeedback(Text.get("decks.importNotSaved"), false);
            return;
        }
        openDeck(result.deck());
        showFeedback(Text.get("decks.imported", sourceName, result.deck().name(),
                importSummary(result.newWords(), result.alreadyHad())), true);
    }

    private void closeImportPanel() {
        setShown(importPanel, false);
        setShown(pastePanel, false);
        setShown(addWordButton, !addWordSection.isVisible());
    }

    /**
     * Shows the add-word form in place of the "+ Add word" button, or, before there is any deck to
     * add to, says so right away (and opens the new deck box) instead of after the word is typed.
     */
    private void openAddForm() {
        if (decks.isEmpty()) {
            openNewDeckEditor();
            showFeedback(Text.get("decks.createFirst"), false);
            return;
        }
        setShown(addWordButton, false);
        setShown(addWordSection, true);
        // Out of the way while adding, so the word list below the form keeps room for several words.
        setShown(workingOn, false);
        feedback.setText("");
        wordField.requestFocus();
    }

    /** Hides the add-word form, clearing anything half typed, and brings back "+ Add word". */
    private void closeAddForm() {
        for (TextField textField : List.of(wordField, readingField, meaningField, exampleField)) {
            textField.clear();
        }
        setShown(addWordSection, false);
        setShown(addWordButton, !importPanel.isVisible());
        workingOn.show(selectedDeck());
    }

    private void deleteSelectedDeck() {
        Deck deck = selectedDeck();
        int deleted = wordBank.countWordsOnlyIn(deck);
        int kept = wordBank.countWordsIn(deck) - deleted;
        String details = Text.get("decks.deleteDetails", wordCount(deleted));
        if (kept > 0) {
            details += " " + Text.get("decks.deleteKept", wordCount(kept));
        }
        deckConfirm.ask(Text.get("decks.deleteQuestion", deck.name()), details, Text.get("decks.deleteDeck"), () -> {
            wordBank.deleteDeck(deck);
            showFeedback(Text.get("decks.deleted", deck.name()), true);
        });
    }

    private void addCard() {
        Card card;
        try {
            card = new Card(
                    wordField.getText(),
                    readingField.getText(),
                    meaningField.getText(),
                    exampleField.getText());
        } catch (IllegalArgumentException e) {
            showFeedback(e.getMessage(), false);
            (wordField.getText().isBlank() ? wordField : meaningField).requestFocus();
            return;
        }
        // Every word goes into a deck: the open one, or in All words the one chosen in "Add to".
        Deck deck = selectedDeck().equals(ALL_WORDS) ? addToPicker.getValue() : selectedDeck();
        if (deck == null || !decks.contains(deck)) {
            showFeedback(Text.get("decks.createFirstButton"), false);
            return;
        }
        card = card.withDeck(deck, true);

        cards.add(card);
        if (!wordBank.save()) {
            cards.remove(cards.size() - 1);
            showFeedback(Text.get("decks.wordNotSaved"), false);
            return;
        }
        closeAddForm();
        wordList.scrollTo(card);
        showFeedback(Text.get("decks.added", card.word()), true);
    }

    /** The right-click menu for the selected words: work on them, or stop if they're all picked already. */
    private void fillWordMenu(ContextMenu menu) {
        menu.getItems().clear();
        List<Card> selected = List.copyOf(wordList.getSelectionModel().getSelectedItems());
        if (selected.isEmpty() || editingCard != null) {
            return;
        }
        Deck deck = selectedDeck();
        boolean allPicked = selected.stream().allMatch(card -> card.isPickedIn(deck));
        String text = selected.size() == 1
                ? Text.get(allPicked ? "decks.stopThis" : "decks.workOnThis")
                : Text.get(allPicked ? "decks.stopThese" : "decks.workOnThese", selected.size());
        MenuItem item = new MenuItem(text);
        item.setOnAction(event -> setPicked(selected, deck, !allPicked));
        menu.getItems().add(item);
    }

    /**
     * Picks {@code selected} as words to work on in {@code deck}, ahead of the automatic ones, or
     * stops. Mastered words are skipped, since they'd leave the list at once, and nothing is picked
     * if the picks alone would be more than the number of words to work on.
     */
    private void setPicked(List<Card> selected, Deck deck, boolean picked) {
        List<Card> changing = selected.stream()
                .filter(card -> card.isPickedIn(deck) != picked)
                .filter(card -> !picked || card.label() != MasteryLabel.MASTERED)
                .toList();
        if (changing.isEmpty()) {
            showFeedback(selected.size() == 1 ? Text.get("decks.alreadyMasteredOne", selected.getFirst().word())
                    : Text.get("decks.alreadyMasteredMany"), false);
            return;
        }
        String which = changing.size() == 1 ? changing.getFirst().word() : wordCount(changing.size());
        int size = settings.wordsToWorkOnProperty().get();
        if (picked && StudyBatch.wouldOverfill(cards, deck, size, changing.size())) {
            showFeedback(Text.get("decks.noRoom", which, size), false);
            return;
        }
        if (!wordBank.setPicked(changing, deck, picked)) {
            showFeedback(Text.get("decks.nothingChanged"), false);
            return;
        }
        showFeedback(Text.get(picked ? "decks.nowWorkingOn" : "decks.stoppedWorkingOn", which), true);
    }

    /** Asks, in the red bar, whether to delete every selected word. */
    private void deleteSelectedCards() {
        List<Card> selected = List.copyOf(wordList.getSelectionModel().getSelectedItems());
        if (selected.isEmpty()) {
            return;
        }
        String question = selected.size() == 1
                ? Text.get("decks.deleteWordQuestion", selected.getFirst().summary())
                : Text.get("decks.deleteWordsQuestion", wordCount(selected.size()));
        String details = selected.size() == 1 ? "" : shortWordList(selected);
        String confirmText = selected.size() == 1 ? Text.get("decks.deleteWord")
                : Text.get("decks.deleteWords", wordCount(selected.size()));
        wordConfirm.ask(question, details, confirmText, () -> deleteCards(selected));
    }

    private void deleteCards(List<Card> toDelete) {
        int deleted = wordBank.deleteCards(toDelete);
        if (deleted < 0) {
            showFeedback(Text.get("decks.nothingDeleted"), false);
            return;
        }
        showFeedback(Text.get("decks.deleted", deleted == 1 ? toDelete.getFirst().word() : wordCount(deleted)), true);
    }

    /** The words in a short list, such as "食べる, 水, 猫" or "食べる, 水, 猫 and 4 more". */
    private static String shortWordList(List<Card> selected) {
        int shown = Math.min(selected.size(), 5);
        String names = String.join(", ", selected.subList(0, shown).stream().map(Card::word).toList());
        return shown < selected.size() ? Text.get("decks.andMore", names, selected.size() - shown) : names;
    }

    private void editSelectedCard() {
        if (wordList.getSelectionModel().getSelectedIndices().size() == 1) {
            startEditing(wordList.getSelectionModel().getSelectedItem());
        }
    }

    /** Turns {@code card}'s row into text boxes for editing. */
    private void startEditing(Card card) {
        wordConfirm.hide();
        editingCard = card;
        focusEditingRow = true;
        wordList.refresh();
    }

    private void cancelEditing() {
        editingCard = null;
        editingRow = null;
        wordList.refresh();
        wordList.requestFocus();
    }

    /** Cancels an edit when the user clicks anywhere outside the row being edited. */
    private void cancelEditingIfClickedOutside(MouseEvent event) {
        if (editingCard != null
                && !isInside(event.getPickResult().getIntersectedNode(), editingRow)) {
            cancelEditing();
        }
    }

    /** Whether {@code node} is {@code container} or inside it. */
    private static boolean isInside(Node node, Node container) {
        for (Node current = node; current != null; current = current.getParent()) {
            if (current == container) {
                return true;
            }
        }
        return false;
    }

    /**
     * Saves the edited text of the card being edited, keeping its label and decks.
     *
     * @return an error message to show under the row, or null if the change was saved
     */
    private String saveEdit(String word, String reading, String meaning, String example) {
        int index = indexOfEditingCard();
        if (index < 0) {
            cancelEditing();
            return null;
        }
        Card original = cards.get(index);
        Card edited;
        try {
            edited = original.withText(word, reading, meaning, example);
        } catch (IllegalArgumentException e) {
            return e.getMessage();
        }
        editingCard = null;
        editingRow = null;
        cards.set(index, edited);
        if (!wordBank.save()) {
            cards.set(index, original);
            showFeedback(Text.get("decks.changesNotKept"), false);
        } else {
            showFeedback(Text.get("decks.saved", edited.word()), true);
        }
        wordList.getSelectionModel().clearAndSelect(visibleCards.indexOf(cards.get(index)));
        wordList.requestFocus();
        return null;
    }

    /** Where the card being edited is in the full list, matching that exact card object. */
    private int indexOfEditingCard() {
        for (int i = 0; i < cards.size(); i++) {
            if (cards.get(i) == editingCard) {
                return i;
            }
        }
        return -1;
    }

    private DeckProgress progressOf(Deck deck) {
        return DeckProgress.of(cards.stream().filter(wordsIn(deck)).toList());
    }

    /** Updates the bar and "63% learned · 2 Mastered · …" line under the deck's title. */
    private void updateProgressSummary() {
        DeckProgress progress = progressOf(selectedDeck());
        progressBar.show(progress);
        if (progress.total() == 0) {
            progressLabel.setText(Text.get("decks.noWordsLearned", 0));
            return;
        }
        List<String> parts = new ArrayList<>();
        parts.add(Text.get("decks.learned", progress.percentLearned()));
        for (MasteryLabel label : List.of(MasteryLabel.MASTERED, MasteryLabel.LEARNING,
                MasteryLabel.STRUGGLING, MasteryLabel.NEW)) {
            parts.add(Text.get("decks.labelCount", progress.count(label), label.displayName()));
        }
        progressLabel.setText(String.join(" · ", parts));
    }

    /** The names of the decks a card is in, such as "First deck", or "No deck". */
    private String deckNames(Card card) {
        List<String> names = decks.stream().filter(card::isIn).map(Deck::name).toList();
        return names.isEmpty() ? Text.get("decks.noDeck") : String.join(", ", names);
    }

    /** Shows or hides a node, and removes hidden nodes from the layout so they leave no gap. */
    private static void setShown(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }

    /**
     * What an import added, such as "5 new words, and 2 you already had joined the deck." or, when
     * every word was already saved, "you already had all 3 words, so they joined the deck."
     */
    static String importSummary(int newWords, int alreadyHad) {
        if (newWords == 0 && alreadyHad > 0) {
            return Text.count("import.allHad", alreadyHad);
        }
        String summary = Text.count("import.newWords", newWords);
        return alreadyHad == 0 ? Text.get("import.summary", summary)
                : Text.get("import.summaryWithHad", summary, alreadyHad);
    }

    private static String wordCount(int count) {
        return Text.count("count.words", count);
    }

    private void showFeedback(String message, boolean success) {
        feedback.setText(message);
        feedback.getStyleClass().removeAll("success", "error");
        feedback.getStyleClass().add(success ? "success" : "error");
    }

    /** A text box whose hint is the {@link Text} for {@code promptKey}. */
    private static TextField field(String promptKey) {
        TextField textField = new TextField();
        textField.promptTextProperty().bind(Text.bind(promptKey));
        return textField;
    }

    /** A button whose text is the {@link Text} for {@code key}. */
    private static Button button(String key) {
        Button button = new Button();
        button.textProperty().bind(Text.bind(key));
        return button;
    }

    /** A menu item whose text is the {@link Text} for {@code key}. */
    private static MenuItem menuItem(String key) {
        MenuItem item = new MenuItem();
        item.textProperty().bind(Text.bind(key));
        return item;
    }

    /**
     * A row in the word list: the word on the left, then (in All words) the decks it is in, and its
     * label, which only quizzes change. While the word is being edited, the row shows text boxes
     * and a Save button instead.
     */
    private class WordCell extends ListCell<Card> {

        private final Label summary = new Label();
        private final Label deckName = new Label();
        private final Label labelTag = new Label();
        private final HBox row;

        private final TextField editWord = field("decks.edit.word");
        private final TextField editReading = field("decks.edit.reading");
        private final TextField editMeaning = field("decks.edit.meaning");
        private final TextField editExample = field("decks.edit.example");
        private final Label editError = new Label();
        private final VBox editBox;
        /** The card the text boxes were last filled from, so a redraw keeps what was typed. */
        private Card filledFrom;

        WordCell() {
            deckName.getStyleClass().add("progress");
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            Button listen = ListenButton.of(speaker, () -> getItem() == null ? ""
                    : ListenButton.speakable(getItem().word(), getItem().reading()));
            row = new HBox(12, summary, listen, spacer, deckName, labelTag);
            row.setAlignment(Pos.CENTER_LEFT);

            editWord.setPrefWidth(110);
            editReading.setPrefWidth(110);
            HBox.setHgrow(editMeaning, Priority.ALWAYS);
            HBox.setHgrow(editExample, Priority.ALWAYS);
            for (TextField textField : List.of(editWord, editReading, editMeaning, editExample)) {
                textField.setOnAction(event -> {
                    // Stop this Enter press here, or the list would treat it as "edit" again.
                    event.consume();
                    save();
                });
                textField.setOnKeyPressed(event -> {
                    if (event.getCode() == KeyCode.ESCAPE) {
                        cancelEditing();
                    }
                });
            }
            Button saveButton = button("common.save");
            saveButton.getStyleClass().add("primary");
            saveButton.setOnAction(event -> save());
            // No Cancel button: clicking outside the row or pressing Escape cancels the edit.
            HBox editRow = new HBox(8, editWord, editReading, editMeaning, editExample, saveButton);
            editRow.setAlignment(Pos.CENTER_LEFT);
            editError.getStyleClass().add("error");
            editBox = new VBox(4, editRow, editError);

            setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && getItem() != null && editingCard == null) {
                    startEditing(getItem());
                }
            });
        }

        private void save() {
            String problem = saveEdit(editWord.getText(), editReading.getText(),
                    editMeaning.getText(), editExample.getText());
            editError.setText(problem == null ? "" : problem);
            setShown(editError, problem != null);
        }

        @Override
        protected void updateItem(Card card, boolean empty) {
            super.updateItem(card, empty);
            setText(null);
            if (empty || card == null) {
                filledFrom = null;
                setGraphic(null);
                return;
            }
            if (card == editingCard) {
                showEditor(card);
                return;
            }
            filledFrom = null;
            summary.setText(card.summary());
            boolean showDeckName = selectedDeck().equals(ALL_WORDS);
            deckName.setText(showDeckName ? deckNames(card) : "");
            setShown(deckName, showDeckName);
            MasteryLabel mastery = card.label();
            labelTag.setText(mastery.displayName());
            labelTag.getStyleClass().removeIf(styleClass -> styleClass.startsWith("mastery-"));
            labelTag.getStyleClass().addAll(
                    "mastery-label", "mastery-" + mastery.name().toLowerCase());
            setGraphic(row);
        }

        private void showEditor(Card card) {
            if (filledFrom != card) {
                filledFrom = card;
                editWord.setText(card.word());
                editReading.setText(card.reading());
                editMeaning.setText(card.meaning());
                editExample.setText(card.example());
                editError.setText("");
                setShown(editError, false);
            }
            setGraphic(editBox);
            editingRow = editBox;
            if (focusEditingRow) {
                focusEditingRow = false;
                // Wait until the boxes are on screen before moving the cursor into them.
                Platform.runLater(() -> {
                    editWord.requestFocus();
                    editWord.end();
                });
            }
        }
    }

    /**
     * A deck in the sidebar: its name and word count, its % learned, and a thin progress bar.
     * Double-clicking a deck's name renames it right there (not All words).
     */
    private class SidebarCell extends ListCell<Deck> {

        private final Label name = new Label();
        private final Label percent = new Label();
        private final ProgressBar bar = new ProgressBar();
        private final VBox box;
        private final TextField nameField = new TextField();
        private final Label nameProblem = new Label();
        private final VBox renameBox = new VBox(4, nameField, nameProblem);
        /** The deck being renamed in this cell, or null when it isn't being renamed. */
        private Deck renaming;

        SidebarCell() {
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            percent.getStyleClass().add("deck-percent");
            bar.getStyleClass().add("deck-progress");
            bar.setMaxWidth(Double.MAX_VALUE);
            box = new VBox(4, new HBox(8, name, spacer, percent), bar);

            nameProblem.getStyleClass().add("error");
            nameProblem.setWrapText(true);
            setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && getItem() != null && !getItem().equals(ALL_WORDS)
                        && renaming == null) {
                    startRenaming(getItem());
                }
            });
            nameField.setOnAction(event -> finishRenaming(true));
            nameField.setOnKeyPressed(event -> {
                if (event.getCode() == KeyCode.ESCAPE) {
                    event.consume();
                    stopRenaming();
                }
            });
            // Clicking away saves the new name, like pressing Enter.
            nameField.focusedProperty().addListener((observable, wasFocused, focused) -> {
                if (!focused && renaming != null) {
                    finishRenaming(false);
                }
            });
            nameField.textProperty().addListener((observable, oldText, newText) -> setShown(nameProblem, false));
        }

        private void startRenaming(Deck deck) {
            renaming = deck;
            nameField.setText(deck.name());
            setShown(nameProblem, false);
            setGraphic(renameBox);
            nameField.requestFocus();
            nameField.selectAll();
        }

        /**
         * Renames the deck to what was typed. A name that can't be used is explained under the
         * box; after clicking away, the explanation goes to the message line and the old name stays.
         */
        private void finishRenaming(boolean pressedEnter) {
            Deck deck = renaming;
            String newName = nameField.getText().strip();
            if (deck == null || newName.equals(deck.name())) {
                stopRenaming();
                return;
            }
            try {
                Deck renamed = wordBank.renameDeck(deck, newName);
                renaming = null;
                showFeedback(Text.get("decks.renamed", renamed.name()), true);
            } catch (IllegalArgumentException e) {
                if (pressedEnter) {
                    nameProblem.setText(e.getMessage());
                    setShown(nameProblem, true);
                    nameField.requestFocus();
                } else {
                    stopRenaming();
                    showFeedback(e.getMessage(), false);
                }
            }
        }

        private void stopRenaming() {
            renaming = null;
            updateItem(getItem(), getItem() == null);
        }

        @Override
        protected void updateItem(Deck deck, boolean empty) {
            super.updateItem(deck, empty);
            setText(null);
            if (empty || deck == null) {
                renaming = null;
                setGraphic(null);
                return;
            }
            if (deck.equals(renaming)) {
                setGraphic(renameBox);
                return;
            }
            renaming = null;
            DeckProgress progress = progressOf(deck);
            name.setText(deck.name() + " (" + progress.total() + ")");
            percent.setText(progress.percentLearned() + "%");
            bar.setProgress(progress.fractionLearned());
            setGraphic(box);
        }
    }

    /** {@code field} with its あ/A switch for typing romaji as hiragana. */
    private static HBox withKanaSwitch(TextField field) {
        HBox row = new HBox(6, field, KanaInput.attach(field));
        row.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(field, Priority.ALWAYS);
        return row;
    }

    /** A deck shown by its name in the "Add to" list. */
    private static class DeckNameCell extends ListCell<Deck> {

        @Override
        protected void updateItem(Deck deck, boolean empty) {
            super.updateItem(deck, empty);
            setText(empty || deck == null ? null : deck.name());
        }
    }
}
