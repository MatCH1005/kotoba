package com.matt.flashcards;

import java.io.File;
import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TitledPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

/**
 * The "Translate" page: type English or Japanese and get a translation, with the Japanese read
 * out in hiragana and romaji (and aloud). With the user's own Claude API key, Claude translates
 * and also explains the sentence word by word, its grammar, and casual and polite ways to say
 * it, in sections that open when clicked. Without a key, MyMemory's free basic translation is
 * used. Past translations are kept in a history at the bottom.
 */
class TranslatePane extends VBox implements Searchable {

    private final ApiKeyStore keys;
    private final TranslationService service;
    private final TranslationHistory history;
    private final JapaneseSpeaker speaker;
    private final WordBank wordBank;
    private final CompletableFuture<JapaneseDictionary> dictionary;
    private final AppSettings settings;

    /** The text box's usual height, and the smallest it can be dragged to. */
    private static final double BOX_HEIGHT = 150;
    private static final double TALLEST_BOX = 900;
    private static final String BOX_HEIGHT_SETTING = "translateBoxHeight";
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    // Translations and key checks wait on the internet, so they run off the UI thread, one at a time.
    private final ExecutorService background = Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().factory());

    private TranslationDirection direction = TranslationDirection.ENGLISH_TO_JAPANESE;
    private TranslationResult shown;
    /** Counts translations, so a slow one that finishes after a newer one is ignored. */
    private int latestRequest;

    private final Label engineBadge = new Label();
    private final ToggleButton settingsButton = new ToggleButton();
    private final VBox settingsPanel = new VBox(10);
    private final Label keyStatus = new Label();
    private final PasswordField keyField = new PasswordField();
    private final Button saveKeyButton = new Button();
    private final Button removeKeyButton = Text.button("tr.removeKey");
    private final Label keyFeedback = new Label();
    private final ConfirmBar removeKeyConfirm = new ConfirmBar();

    private final Label fromLabel = new Label();
    private final Label toLabel = new Label();
    private final TextArea input = new TextArea();
    private final Button translateButton = Text.button("tr.translate");
    private final Label inputProblem = new Label();

    private final VBox outputCard = new VBox(10);
    private final Label outputPlaceholder = Text.label("tr.placeholder");
    private final HBox outputLoading;
    private final Label loadingText = new Label();
    private final Label outputError = new Label();
    private final Label outputText = new Label();
    private final Button copyButton = new Button();
    private final Label engineUsed = new Label();
    private final HBox outputFooter;

    private final Label fallbackNotice = new Label();
    private final Label note = new Label();

    private final VBox pronunciationCard = new VBox(6);
    private final Label hiragana = new Label();
    private final Label romaji = new Label();
    private final Label readingNote = new Label();
    private final Button listenButton = Text.button("tr.listen");
    private final Label listenProblem = new Label();

    private final Label extrasHint = new Label();
    private final VBox wordsBox = new VBox();
    private final Label wordsFeedback = new Label();
    private final VBox grammarBox = new VBox(12);
    private final VBox alternativesBox = new VBox();
    private final TitledPane wordsSection = section(wordsBox);
    private final TitledPane grammarSection = section(grammarBox);
    private final TitledPane alternativesSection = section(alternativesBox);

    private final ListView<TranslationHistory.Entry> historyList = new ListView<>();
    private final TitledPane historySection;
    private final Label historyFeedback = new Label();
    private final ConfirmBar clearHistoryConfirm = new ConfirmBar();

    TranslatePane(ApiKeyStore keys, TranslationHistory history, JapaneseSpeaker speaker, WordBank wordBank,
            AppSettings settings,
            CompletableFuture<JapaneseDictionary> dictionary) {
        this.wordBank = wordBank;
        this.dictionary = dictionary;
        this.settings = settings;
        this.keys = keys;
        this.history = history;
        this.speaker = speaker;
        this.service = new TranslationService(keys, key -> new ClaudeTranslator(http, key), new MyMemoryTranslator(http));

        // ---------- Title row: which service translates, and the settings for the API key ----------
        engineBadge.getStyleClass().add("engine-badge");
        settingsButton.textProperty().bind(Text.bind("tr.settings"));
        copyButton.setText(Text.get("tr.copy"));
        settingsButton.setOnAction(event -> showSettings(settingsButton.isSelected()));
        Region titleSpacer = new Region();
        HBox.setHgrow(titleSpacer, Priority.ALWAYS);
        HBox titleRow = new HBox(12, PageTitle.of(NavMenu.Page.TRANSLATE, "deck-title"), titleSpacer,
                engineBadge, settingsButton);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        buildSettingsPanel();

        // ---------- Input and output, side by side, with ⇄ between ----------
        fromLabel.getStyleClass().add("section-title");
        toLabel.getStyleClass().add("section-title");
        input.setWrapText(true);
        input.setMinHeight(BOX_HEIGHT);
        input.setPrefHeight(Math.clamp(settings.number(BOX_HEIGHT_SETTING, BOX_HEIGHT), BOX_HEIGHT, TALLEST_BOX));
        input.promptTextProperty().bind(Text.bind("tr.prompt"));
        input.accessibleTextProperty().bind(Text.bind("tr.inputAccessible"));
        input.getStyleClass().add("translate-input");
        input.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER && event.isShortcutDown()) {
                translate();
                event.consume();
            }
        });
        input.textProperty().addListener((observable, oldText, newText) -> inputProblem.setText(""));
        translateButton.getStyleClass().add("primary");
        translateButton.setOnAction(event -> translate());
        translateButton.setTooltip(new Tooltip("Ctrl+Enter"));
        Button clearButton = Text.button("tr.clear");
        clearButton.setOnAction(event -> {
            input.clear();
            showPlaceholder();
            input.requestFocus();
        });
        inputProblem.getStyleClass().add("error");
        inputProblem.setWrapText(true);
        Button pictureButton = Text.button("tr.picture");
        pictureButton.setTooltip(Text.tooltip("tr.pictureTip"));
        pictureButton.setOnAction(event -> choosePicture());
        // Ctrl+V with a screenshot (not text) on the clipboard reads the Japanese in it.
        addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            Clipboard clipboard = Clipboard.getSystemClipboard();
            if (event.isShortcutDown() && event.getCode() == KeyCode.V && clipboard.hasImage()
                    && !clipboard.hasString()) {
                event.consume();
                readPastedPicture(clipboard.getImage());
            }
        });
        HBox inputButtons = new HBox(10, translateButton, clearButton, pictureButton, inputProblem);
        inputButtons.setAlignment(Pos.CENTER_LEFT);
        Region fromSpacer = new Region();
        HBox.setHgrow(fromSpacer, Priority.ALWAYS);
        HBox fromRow = new HBox(8, fromLabel, fromSpacer, KanaInput.attach(input));
        fromRow.setAlignment(Pos.CENTER_LEFT);
        VBox inputColumn = new VBox(8, fromRow, input, resizeGrip(), inputButtons);
        HBox.setHgrow(inputColumn, Priority.ALWAYS);
        inputColumn.setPrefWidth(400);

        Button swapButton = new Button("⇄");
        swapButton.getStyleClass().add("swap-button");
        swapButton.setTooltip(Text.tooltip("tr.swap"));
        swapButton.setOnAction(event -> swap());
        // ⇄ sits level with the top of the two boxes, below the header rows.
        Region swapSpacer = new Region();
        swapSpacer.minHeightProperty().bind(fromRow.heightProperty());
        VBox swapColumn = new VBox(8, swapSpacer, swapButton);

        outputPlaceholder.getStyleClass().add("translate-placeholder");
        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setMaxSize(28, 28);
        outputLoading = new HBox(10, spinner, loadingText);
        outputLoading.setAlignment(Pos.CENTER_LEFT);
        outputError.getStyleClass().add("error");
        outputError.setWrapText(true);
        outputText.getStyleClass().add("translation-text");
        outputText.setWrapText(true);
        copyButton.setOnAction(event -> copy(shown == null ? "" : shown.translation(), copyButton));
        engineUsed.getStyleClass().add("engine-used");
        Region footerSpacer = new Region();
        HBox.setHgrow(footerSpacer, Priority.ALWAYS);
        outputFooter = new HBox(10, copyButton, footerSpacer, engineUsed);
        outputFooter.setAlignment(Pos.CENTER_LEFT);
        outputCard.getStyleClass().add("translation-card");
        // The translation box is as tall as the text box (and its top lines up with it), so the
        // two stay level when the text box is dragged taller. A long translation can still grow it.
        outputCard.minHeightProperty().bind(input.heightProperty());
        HBox toRow = new HBox(toLabel);
        toRow.setAlignment(Pos.CENTER_LEFT);
        toRow.minHeightProperty().bind(fromRow.heightProperty());
        VBox outputColumn = new VBox(8, toRow, outputCard);
        HBox.setHgrow(outputColumn, Priority.ALWAYS);
        outputColumn.setPrefWidth(400);

        HBox columns = new HBox(12, inputColumn, swapColumn, outputColumn);

        fallbackNotice.getStyleClass().add("fallback-notice");
        fallbackNotice.setWrapText(true);
        fallbackNotice.setMaxWidth(Double.MAX_VALUE);
        note.getStyleClass().add("translation-note");
        note.setWrapText(true);
        note.setMaxWidth(Double.MAX_VALUE);

        // ---------- Pronunciation: the Japanese in hiragana and romaji, and read aloud ----------
        Label pronunciationTitle = Text.label("tr.pronunciation");
        pronunciationTitle.getStyleClass().add("card-heading");
        hiragana.getStyleClass().add("pronunciation-kana");
        hiragana.setWrapText(true);
        romaji.getStyleClass().add("pronunciation-romaji");
        romaji.setWrapText(true);
        readingNote.setWrapText(true);
        readingNote.getStyleClass().add("reading-note");
        listenButton.setOnAction(event -> listen(shown == null ? "" : shown.japaneseText()));
        listenProblem.getStyleClass().add("error");
        setShown(listenButton, false);
        speaker.available().thenAccept(available -> Platform.runLater(() -> setShown(listenButton, available)));
        HBox pronunciationTop = new HBox(12, pronunciationTitle, listenButton, listenProblem);
        pronunciationTop.setAlignment(Pos.CENTER_LEFT);
        pronunciationCard.getChildren().addAll(pronunciationTop, hiragana, romaji, readingNote);
        pronunciationCard.getStyleClass().add("translation-card");

        // ---------- Claude's explanations, each in a section that opens when clicked ----------
        // The word list is what words are added to decks from, so it starts open.
        wordsSection.setExpanded(true);
        wordsFeedback.setWrapText(true);
        // Index the dictionary for splitting sentences in the background, so the first translation is quick.
        dictionary.thenAcceptAsync(JapaneseDictionary::sentenceWords, background);
        extrasHint.setWrapText(true);
        extrasHint.getStyleClass().add("extras-hint");
        extrasHint.textProperty().bind(Text.bind("tr.extrasHint"));

        historyList.getStyleClass().add("word-list");
        historyList.setCellFactory(list -> new HistoryCell());
        historyList.setPlaceholder(Text.label("tr.historyEmpty"));
        historyList.setPrefHeight(260);
        historyList.setOnMouseClicked(event -> openHistoryEntry(historyList.getSelectionModel().getSelectedItem()));
        historyList.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER) {
                openHistoryEntry(historyList.getSelectionModel().getSelectedItem());
            }
        });
        Button clearHistoryButton = Text.button("tr.clearHistory");
        clearHistoryButton.setOnAction(event -> clearHistoryConfirm.ask(Text.get("tr.clearHistoryQuestion"),
                Text.get("tr.clearHistoryDetails", history.entries().size()), Text.get("tr.clearHistory"),
                this::clearHistory));
        clearHistoryButton.disableProperty().bind(Bindings.isEmpty(history.entries()));
        historyFeedback.setWrapText(true);
        HBox historyButtons = new HBox(12, clearHistoryButton, historyFeedback);
        historyButtons.setAlignment(Pos.CENTER_LEFT);
        historySection = section(new VBox(10, historyList, historyButtons, clearHistoryConfirm));
        historySection.textProperty().bind(Text.bind("tr.history"));
        loadHistory();

        VBox content = new VBox(14, columns, fallbackNotice, note, pronunciationCard, wordsSection, extrasHint,
                grammarSection, alternativesSection, historySection);
        content.setPadding(new Insets(4, 4, 20, 0));
        ScrollPane scroller = new ScrollPane(content);
        scroller.setFitToWidth(true);
        scroller.getStyleClass().add("plain-scroll");
        VBox.setVgrow(scroller, Priority.ALWAYS);

        setSpacing(12);
        setPadding(new Insets(20));
        getChildren().addAll(titleRow, settingsPanel, scroller);

        setDirection(direction);
        showPlaceholder();
        updateEngine();
        // What is written as the page changes (the languages, the result, the engine) is written again.
        Text.languageProperty().addListener((observable, oldLanguage, newLanguage) -> {
            setDirection(direction);
            copyButton.setText(Text.get("tr.copy"));
            loadingText.setText(Text.get("tr.translating"));
            if (shown != null) {
                showResult(shown);
            }
            updateEngine();
            historyList.refresh();
        });
    }

    /**
     * A small bar under the text box: drag it down to make the box taller (the translation box
     * grows with it, so they stay level), or up to shrink it back. The height is remembered.
     */
    private Node resizeGrip() {
        Region bar = new Region();
        bar.getStyleClass().add("resize-grip");
        HBox grip = new HBox(bar);
        grip.setAlignment(Pos.CENTER);
        grip.setCursor(Cursor.S_RESIZE);
        grip.setPadding(new Insets(2, 0, 2, 0));
        Tooltip.install(grip, Text.tooltip("tr.dragBox"));
        double[] dragStart = new double[2];
        grip.setOnMousePressed(event -> {
            dragStart[0] = event.getScreenY();
            dragStart[1] = input.getHeight();
        });
        grip.setOnMouseDragged(event -> input.setPrefHeight(
                Math.clamp(dragStart[1] + event.getScreenY() - dragStart[0], BOX_HEIGHT, TALLEST_BOX)));
        grip.setOnMouseReleased(event -> settings.setNumber(BOX_HEIGHT_SETTING, input.getPrefHeight()));
        return grip;
    }

    @Override
    public void focusSearch() {
        input.requestFocus();
    }

    // ---------- Translating ----------

    private void translate() {
        String text = input.getText().strip();
        if (text.isEmpty()) {
            inputProblem.setText(Text.get("tr.typeFirst"));
            input.requestFocus();
            return;
        }
        // Japanese text always goes into English and English into Japanese, whichever way was chosen.
        setDirection(TranslationDirection.forText(text, direction));
        TranslationDirection requestedDirection = direction;
        int request = ++latestRequest;
        loadingText.setText(Text.get("tr.translating"));
        showOnly(outputLoading);
        translateButton.setDisable(true);
        runInBackground(() -> {
            try {
                return service.translate(text, requestedDirection);
            } catch (Translator.TranslationException e) {
                throw new CompletionException(e);
            }
        }).whenComplete((result, error) -> Platform.runLater(() -> {
            if (request != latestRequest) {
                return;
            }
            translateButton.setDisable(false);
            if (error != null) {
                showError(messageOf(error));
                return;
            }
            showResult(result);
            if (!history.add(result, LocalDateTime.now())) {
                historyFeedback.setText(Text.get("tr.historyNotSaved"));
                historyFeedback.getStyleClass().setAll("label", "error");
            }
        }));
    }

    // ---------- Reading Japanese from a picture ----------

    private void choosePicture() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(Text.get("tr.chooserTitle"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                Text.get("tr.pictures"), "*.png", "*.jpg", "*.jpeg", "*.bmp", "*.gif", "*.tif", "*.tiff"));
        File chosen = chooser.showOpenDialog(getScene().getWindow());
        if (chosen != null) {
            readPicture(() -> chosen.toPath());
        }
    }

    private void readPastedPicture(Image pasted) {
        readPicture(() -> PictureReader.saveAsTemporaryPng(pasted));
    }

    /** A picture file to read, which may take a moment to prepare (such as saving a pasted one). */
    private interface PictureSource {
        Path get() throws IOException;
    }

    /**
     * Reads the Japanese in a picture in the background, puts it in the text box, and translates
     * it. The text stays editable, so a misread character can be fixed and translated again.
     */
    private void readPicture(PictureSource source) {
        int request = ++latestRequest;
        loadingText.setText(Text.get("tr.readingPicture"));
        showOnly(outputLoading);
        showExtras(null);
        translateButton.setDisable(true);
        runInBackground(() -> {
            try {
                return PictureReader.read(source.get());
            } catch (IOException e) {
                throw new CompletionException(e);
            }
        }).whenComplete((text, error) -> Platform.runLater(() -> {
            if (request != latestRequest) {
                return;
            }
            translateButton.setDisable(false);
            if (error != null) {
                showError(messageOf(error));
            } else if (text.isBlank()) {
                showError(Text.get("tr.noJapanese"));
            } else {
                input.setText(text);
                translate();
            }
        }));
    }

    private void swap() {
        // Like other translators, the translation becomes the new text to translate.
        if (shown != null) {
            input.setText(shown.translation());
        }
        setDirection(direction.swapped());
        showPlaceholder();
        input.requestFocus();
        input.end();
    }

    private void setDirection(TranslationDirection newDirection) {
        direction = newDirection;
        fromLabel.setText(direction.shownFromName());
        toLabel.setText(direction.shownToName());
    }

    private void showPlaceholder() {
        shown = null;
        latestRequest++;
        translateButton.setDisable(false);
        showOnly(outputPlaceholder);
        showExtras(null);
    }

    private void showError(String message) {
        shown = null;
        outputError.setText(message);
        showOnly(outputError);
        showExtras(null);
    }

    private void showResult(TranslationResult result) {
        shown = result;
        if (!input.getText().strip().equals(result.source())) {
            input.setText(result.source());
        }
        setDirection(result.direction());
        outputText.setText(result.translation());
        boolean claude = result.engine() == TranslationResult.Engine.CLAUDE;
        engineUsed.setText(Text.get(claude ? "tr.byClaude" : "tr.byMyMemory"));
        engineUsed.getStyleClass().setAll("label", "engine-used", claude ? "engine-claude" : "engine-mymemory");
        outputCard.getChildren().setAll(outputText, outputFooter);
        showExtras(result);
    }

    /** Shows only {@code node} in the output box, such as the spinner or an error. */
    private void showOnly(Node node) {
        outputCard.getChildren().setAll(node);
    }

    /** Fills in the notes, pronunciation, and Claude's sections for {@code result}, or hides them for null. */
    private void showExtras(TranslationResult result) {
        listenProblem.setText("");
        setShown(fallbackNotice, result != null && !result.fallbackReason().isEmpty());
        if (result != null) {
            fallbackNotice.setText(Text.get("tr.fallback", result.fallbackReason()));
        }
        setShown(note, result != null && !result.note().isBlank());
        note.setText(result == null ? "" : Text.get("tr.note", result.note()));

        setShown(pronunciationCard, result != null);
        if (result != null) {
            fillPronunciation(result);
        }

        boolean claude = result != null && result.engine() == TranslationResult.Engine.CLAUDE;
        setShown(extrasHint, result != null && !claude);
        fillWords(result);
        fillGrammar(claude ? result.grammar() : List.of());
        fillAlternatives(claude ? result.alternatives() : List.of());
    }

    /**
     * Fills "Words in this sentence": Claude's word-by-word breakdown when Claude translated,
     * otherwise the words the bundled dictionary finds in the Japanese. Right-clicking a word
     * adds it to a deck.
     */
    private void fillWords(TranslationResult result) {
        wordsBox.getChildren().clear();
        wordsFeedback.setText("");
        List<WordRow> rows = result == null ? List.of() : wordRows(result);
        wordsSection.setText(Text.get("tr.words", rows.size()));
        setShown(wordsSection, !rows.isEmpty());
        if (rows.isEmpty()) {
            return;
        }
        HBox header = breakdownRow(label(Text.get("tr.col.japanese")), label(Text.get("tr.col.reading")),
                label(Text.get("tr.col.romaji")), label(Text.get("tr.col.meaning")));
        header.getStyleClass().add("breakdown-header");
        Label hint = label(Text.get("tr.rightClick"));
        wordsBox.getChildren().addAll(hint, header);
        for (WordRow row : rows) {
            wordsBox.getChildren().add(wordRow(row));
        }
        wordsBox.getChildren().add(wordsFeedback);
    }

    /** One word in the list, and the dictionary entry it is added to a deck as. */
    private record WordRow(String asWritten, DictionaryEntry entry) {
    }

    private List<WordRow> wordRows(TranslationResult result) {
        if (result.engine() == TranslationResult.Engine.CLAUDE && !result.words().isEmpty()) {
            return result.words().stream()
                    .map(word -> new WordRow(word.japanese(), new DictionaryEntry(word.japanese(), word.reading(),
                            PartOfSpeech.guessFromMeaning(word.meaning()), false, word.meaning())))
                    .toList();
        }
        JapaneseDictionary loaded = dictionary.getNow(null);
        if (loaded == null) {
            // Still loading: fill the list in once the dictionary is ready, if this is still shown.
            dictionary.thenRun(() -> Platform.runLater(() -> {
                if (shown == result) {
                    fillWords(result);
                }
            }));
            return List.of();
        }
        return loaded.sentenceWords().wordsIn(result.japaneseText()).stream()
                .map(found -> new WordRow(found.asWritten(), found.entry()))
                .toList();
    }

    private HBox wordRow(WordRow word) {
        DictionaryEntry entry = word.entry();
        Label japanese = label(entry.written());
        japanese.getStyleClass().add("breakdown-japanese");
        Button listen = ListenButton.of(speaker, () -> ListenButton.speakable(entry.written(), entry.reading()));
        HBox wordAndListen = new HBox(6, japanese, listen);
        wordAndListen.setAlignment(Pos.CENTER_LEFT);
        VBox japaneseColumn = new VBox(wordAndListen);
        // A conjugated word is listed in its dictionary form; say how it appeared in the sentence.
        if (!word.asWritten().equals(entry.written())) {
            japaneseColumn.getChildren().add(label(Text.get("tr.asWritten", word.asWritten())));
        }
        Label meaning = label(entry.meaning());
        HBox row = breakdownRow(japaneseColumn, label(entry.reading()), label(Romaji.of(entry.reading())), meaning);
        row.getStyleClass().add("word-row");
        ContextMenu menu = new ContextMenu();
        row.setOnContextMenuRequested(event -> {
            AddToDeckMenu.fill(menu, List.of(entry), wordBank, wordsFeedback);
            menu.show(row, event.getScreenX(), event.getScreenY());
            event.consume();
        });
        return row;
    }

    private static HBox breakdownRow(Region japanese, Label reading, Label romaji, Label meaning) {
        for (Region column : List.of(japanese, reading, romaji)) {
            column.setMinWidth(130);
            column.setPrefWidth(130);
        }
        meaning.setWrapText(true);
        meaning.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(meaning, Priority.ALWAYS);
        HBox row = new HBox(12, japanese, reading, romaji, meaning);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("breakdown-row");
        return row;
    }

    /**
     * Shows how the Japanese is read, in hiragana and romaji. Claude gives its own reading; text
     * all in kana is read as written; otherwise the reading is built from the dictionary's words,
     * with a quiet note that it may be wrong for names.
     */
    private void fillPronunciation(TranslationResult result) {
        String kana = result.hiragana();
        List<String> notes = new ArrayList<>();
        if (kana.isEmpty()) {
            JapaneseDictionary loaded = dictionary.getNow(null);
            if (loaded == null) {
                notes.add(Text.get("tr.loadingReading"));
                dictionary.thenRun(() -> Platform.runLater(() -> {
                    if (shown == result) {
                        fillPronunciation(result);
                    }
                }));
            } else {
                SentenceWords.Reading reading = loaded.sentenceWords().readingOf(result.japaneseText());
                kana = reading.hiragana();
                notes.add(Text.get("tr.readingsNote"));
                if (!reading.allFound()) {
                    notes.add(Text.get("tr.notFound"));
                }
            }
        }
        hiragana.setText(kana);
        romaji.setText(kana.isEmpty() ? "" : Romaji.of(kana));
        readingNote.setText(String.join(" ", notes));
        setShown(hiragana, !kana.isEmpty());
        setShown(romaji, !kana.isEmpty());
        setShown(readingNote, !notes.isEmpty());
    }

    private void fillGrammar(List<TranslationResult.GrammarNote> notes) {
        grammarSection.setText(Text.get("tr.grammar", notes.size()));
        setShown(grammarSection, !notes.isEmpty());
        grammarBox.getChildren().clear();
        for (TranslationResult.GrammarNote grammarNote : notes) {
            Label part = label(grammarNote.part());
            part.getStyleClass().add("grammar-part");
            Label explanation = label(grammarNote.explanation());
            explanation.setWrapText(true);
            grammarBox.getChildren().add(new VBox(2, part, explanation));
        }
    }

    private void fillAlternatives(List<TranslationResult.Alternative> alternatives) {
        alternativesSection.setText(Text.get("tr.alternatives", alternatives.size()));
        setShown(alternativesSection, !alternatives.isEmpty());
        alternativesBox.getChildren().clear();
        for (TranslationResult.Alternative alternative : alternatives) {
            Label style = label(alternative.style());
            style.getStyleClass().add("alternative-style");
            Label japanese = label(alternative.japanese());
            japanese.getStyleClass().add("alternative-japanese");
            japanese.setWrapText(true);
            Label reading = label(alternative.reading() + "  ·  " + alternative.romaji());
            reading.setWrapText(true);
            Label english = label(alternative.english());
            english.setWrapText(true);
            VBox text = new VBox(2, japanese, reading, english);
            HBox.setHgrow(text, Priority.ALWAYS);
            Button copy = new Button(Text.get("tr.copy"));
            copy.setOnAction(event -> copy(alternative.japanese(), copy));
            HBox buttons = new HBox(8, copy);
            if (listenButton.isVisible()) {
                Button listen = new Button("🔊");
                listen.setTooltip(Text.tooltip("listen"));
                listen.setOnAction(event -> listen(alternative.japanese()));
                buttons.getChildren().addFirst(listen);
            }
            buttons.setAlignment(Pos.TOP_RIGHT);
            HBox row = new HBox(14, style, text, buttons);
            row.getStyleClass().add("breakdown-row");
            alternativesBox.getChildren().add(row);
        }
    }

    private void copy(String text, Button button) {
        ClipboardContent content = new ClipboardContent();
        content.putString(text);
        Clipboard.getSystemClipboard().setContent(content);
        // Brief feedback on the button itself, so it's clear the copy worked.
        String label = button.getText();
        String copied = Text.get("tr.copied");
        if (label.equals(copied)) {
            return;
        }
        button.setText(copied);
        PauseTransition reset = new PauseTransition(javafx.util.Duration.seconds(1.5));
        reset.setOnFinished(event -> button.setText(label));
        reset.play();
    }

    private void listen(String japanese) {
        if (japanese.isBlank()) {
            return;
        }
        try {
            speaker.speak(japanese);
            listenProblem.setText("");
        } catch (IOException e) {
            listenProblem.setText(Text.get("audio.failed"));
        }
    }

    // ---------- History ----------

    private void loadHistory() {
        try {
            history.load();
        } catch (IOException e) {
            historyFeedback.setText(Text.get("tr.historyNotLoaded"));
            historyFeedback.getStyleClass().setAll("label", "error");
        }
        historyList.setItems(history.entries());
    }

    private void openHistoryEntry(TranslationHistory.Entry entry) {
        if (entry == null) {
            return;
        }
        latestRequest++;
        translateButton.setDisable(false);
        input.setText(entry.result().source());
        showResult(entry.result());
    }

    private void clearHistory() {
        boolean saved = history.clear();
        historyFeedback.setText(Text.get(saved ? "tr.historyCleared" : "tr.historyNotCleared"));
        historyFeedback.getStyleClass().setAll("label", saved ? "success" : "error");
    }

    /** One past translation: what was typed, its translation, and when and how it was translated. */
    private static class HistoryCell extends ListCell<TranslationHistory.Entry> {

        private final Label source = new Label();
        private final Label translation = new Label();
        private final Label details = new Label();
        private final VBox box = new VBox(2, source, translation, details);

        HistoryCell() {
            source.getStyleClass().add("history-source");
            details.getStyleClass().add("progress");
        }

        @Override
        protected void updateItem(TranslationHistory.Entry entry, boolean empty) {
            super.updateItem(entry, empty);
            setText(null);
            if (empty || entry == null) {
                setGraphic(null);
                return;
            }
            TranslationResult result = entry.result();
            source.setText(firstLine(result.source()));
            translation.setText(firstLine(result.translation()));
            details.setText(result.direction().shownFromName() + " → " + result.direction().shownToName() + "  ·  "
                    + result.engine().displayName() + "  ·  " + when(entry.translatedAt()));
            setGraphic(box);
        }

        private static String firstLine(String text) {
            String line = text.lines().findFirst().orElse("");
            return line.length() > 90 ? line.substring(0, 90) + "…" : line;
        }

        private static String when(String translatedAt) {
            try {
                return DateTimeFormatter.ofPattern(Text.get("tr.historyTime"), Text.language().locale())
                        .format(LocalDateTime.parse(translatedAt));
            } catch (DateTimeParseException e) {
                return translatedAt;
            }
        }
    }

    // ---------- Settings: the Claude API key ----------

    private void buildSettingsPanel() {
        Label heading = Text.label("tr.keyHeading");
        heading.getStyleClass().add("section-title");
        Label explanation = Text.label("tr.keyExplanation");
        explanation.setWrapText(true);

        keyField.promptTextProperty().bind(Text.bind("tr.keyPrompt"));
        keyField.setPrefColumnCount(34);
        keyField.setOnAction(event -> saveKey());
        keyField.textProperty().addListener((observable, oldText, newText) -> keyFeedback.setText(""));
        saveKeyButton.getStyleClass().add("primary");
        saveKeyButton.setOnAction(event -> saveKey());
        removeKeyButton.setOnAction(event -> removeKeyConfirm.ask(Text.get("tr.removeKeyQuestion"),
                Text.get("tr.removeKeyDetails"), Text.get("tr.removeKey"), this::removeKey));
        HBox keyRow = new HBox(10, keyField, saveKeyButton, removeKeyButton);
        keyRow.setAlignment(Pos.CENTER_LEFT);
        keyFeedback.setWrapText(true);

        settingsPanel.getChildren().addAll(heading, explanation, keyStatus, keyRow, keyFeedback, removeKeyConfirm);
        settingsPanel.getStyleClass().add("settings-panel");
        // Keep the panel tall enough for its wrapped text instead of letting the page squeeze it.
        settingsPanel.setMinHeight(Region.USE_PREF_SIZE);
        setShown(settingsPanel, false);
    }

    private void showSettings(boolean show) {
        settingsButton.setSelected(show);
        setShown(settingsPanel, show);
        if (show) {
            keyFeedback.setText("");
            keyField.requestFocus();
        }
    }

    private void saveKey() {
        String key;
        try {
            key = ApiKeyStore.check(keyField.getText());
        } catch (IllegalArgumentException e) {
            showKeyFeedback(e.getMessage(), false);
            return;
        }
        saveKeyButton.setDisable(true);
        showKeyFeedback(Text.get("tr.checkingKey"), true);
        runInBackground(() -> {
            try {
                // Check it works before saving, so a typo doesn't silently turn Claude off.
                ClaudeTranslator.checkKey(http, key);
                keys.save(key);
                return key;
            } catch (Translator.TranslationException | IOException e) {
                throw new CompletionException(e);
            }
        }).whenComplete((saved, error) -> Platform.runLater(() -> {
            saveKeyButton.setDisable(false);
            if (error != null) {
                Throwable cause = error instanceof CompletionException ? error.getCause() : error;
                showKeyFeedback(cause instanceof IOException
                        ? Text.get("tr.keyNotSavedIo", cause.getMessage())
                        : Text.get("tr.keyNotSaved", cause.getMessage()), false);
                return;
            }
            keyField.clear();
            showKeyFeedback(Text.get("tr.keySaved"), true);
            updateEngine();
        }));
    }

    private void removeKey() {
        try {
            keys.remove();
            showKeyFeedback(Text.get("tr.keyRemoved"), true);
        } catch (IOException e) {
            showKeyFeedback(Text.get("tr.keyNotRemoved", e.getMessage()), false);
        }
        updateEngine();
    }

    private void showKeyFeedback(String message, boolean fine) {
        keyFeedback.setText(message);
        keyFeedback.getStyleClass().setAll("label", fine ? "success" : "error");
    }

    /** Updates the badge and the settings to show whether Claude or MyMemory will translate. */
    private void updateEngine() {
        boolean claude = service.preferredEngine() == TranslationResult.Engine.CLAUDE;
        engineBadge.setText(Text.get(claude ? "tr.usingClaude" : "tr.usingMyMemory"));
        engineBadge.getStyleClass().setAll("label", "engine-badge", claude ? "engine-claude" : "engine-mymemory");
        Tooltip.install(engineBadge, new Tooltip(Text.get(claude ? "tr.claudeTip" : "tr.myMemoryTip")));
        setShown(removeKeyButton, claude);
        saveKeyButton.setText(Text.get(claude ? "tr.replaceKey" : "tr.saveKey"));
        keyStatus.setText(Text.get(claude ? "tr.keyIsSaved" : "tr.noKey"));
        if (claude) {
            // Showing which key is saved means decrypting it, which takes a moment.
            runInBackground(() -> {
                try {
                    return keys.key();
                } catch (IOException e) {
                    throw new CompletionException(e);
                }
            }).whenComplete((key, error) -> Platform.runLater(() -> {
                if (error != null) {
                    keyStatus.setText(messageOf(error));
                } else if (key.isPresent()) {
                    keyStatus.setText(Text.get("tr.keySavedMasked", ApiKeyStore.masked(key.get())));
                }
            }));
        }
    }

    // ---------- Small helpers ----------

    private <T> CompletableFuture<T> runInBackground(Supplier<T> work) {
        return CompletableFuture.supplyAsync(work, background);
    }

    private static String messageOf(Throwable error) {
        Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
        return Optional.ofNullable(cause.getMessage()).orElse(Text.get("tr.somethingWrong"));
    }

    private static TitledPane section(Node content) {
        TitledPane pane = new TitledPane("", content);
        pane.setExpanded(false);
        pane.setAnimated(false);
        pane.getStyleClass().add("translate-section");
        return pane;
    }

    private static Label label(String text) {
        return new Label(text);
    }

    private static void setShown(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }
}
