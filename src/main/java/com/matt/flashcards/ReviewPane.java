package com.matt.flashcards;

import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * The "Review" tab: practice flipping through a deck (or all words). Each card shows its word,
 * then its reading, meaning, and example. Reviewing doesn't change progress; only quizzes do.
 */
class ReviewPane extends VBox {

    private final ObservableList<Card> cards;
    private ReviewSession session;
    private boolean deckChanged = true;

    private final Label progress = new Label();
    private final Label word = new Label();
    private final Label reading = new Label();
    private final Label meaning = new Label();
    private final Label example = new Label();
    private final Label message = new Label();
    private final Button showAnswerButton = new Button();
    private final Button nextButton = new Button();
    private final Button restartButton = new Button();
    private final DeckPicker deckPicker;
    private final AppSettings settings;
    private final WordsChoice wordsChoice;
    /** Holds the 🔊 button; shown only after the answer, since hearing the word gives away its reading. */
    private final HBox listenRow;

    ReviewPane(WordBank wordBank, JapaneseSpeaker speaker, AppSettings settings) {
        this.settings = settings;
        wordsChoice = new WordsChoice(settings.wordsToWorkOnProperty(), false);
        this.cards = wordBank.cards();
        deckPicker = new DeckPicker(wordBank.decks());
        cards.addListener((ListChangeListener<Card>) change -> {
            while (change.next()) {
                // Quiz answers and edits replace a card in place; only added or deleted
                // words should restart the review.
                if (!change.wasReplaced() && (change.wasAdded() || change.wasRemoved())) {
                    deckChanged = true;
                }
                // Studying the next words, a word just Mastered in a quiz makes room for the next one.
                if (change.wasReplaced() && wordsChoice.isWorkOn()) {
                    deckChanged = true;
                }
            }
        });

        progress.getStyleClass().add("progress");
        word.getStyleClass().add("card-word");
        reading.getStyleClass().add("card-reading");
        meaning.getStyleClass().add("card-meaning");
        example.getStyleClass().add("card-example");
        message.getStyleClass().add("card-message");
        for (Label label : new Label[] {word, reading, meaning, example, message}) {
            label.setWrapText(true);
        }

        listenRow = new HBox(ListenButton.of(speaker, () -> session == null || session.isFinished() ? ""
                : ListenButton.speakable(session.currentCard().word(), session.currentCard().reading())));
        listenRow.setAlignment(Pos.CENTER);
        VBox card = new VBox(10, word, reading, listenRow, meaning, example, message);
        card.getStyleClass().add("flashcard");
        card.setAlignment(Pos.CENTER);
        VBox.setVgrow(card, Priority.ALWAYS);

        showAnswerButton.textProperty().bind(Text.bind("review.showAnswer"));
        nextButton.textProperty().bind(Text.bind("review.next"));
        restartButton.textProperty().bind(Text.bind("review.restart"));
        showAnswerButton.getStyleClass().add("primary");
        showAnswerButton.setOnAction(event -> reveal());
        nextButton.getStyleClass().add("primary");
        nextButton.setOnAction(event -> nextCard());
        restartButton.setOnAction(event -> startNewSession());
        HBox buttons = new HBox(12, showAnswerButton, nextButton, restartButton, InfoHint.forKey("review.hint"));
        buttons.setAlignment(Pos.CENTER);

        addEventFilter(KeyEvent.KEY_PRESSED, this::handleKey);

        deckPicker.setOnDeckChanged(this::startNewSession);
        wordsChoice.setOnChanged(this::startNewSession);
        HBox reviewTitle = PageTitle.of(NavMenu.Page.REVIEW, "section-title");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox topRow = new HBox(16, reviewTitle, deckPicker, spacer, progress);
        topRow.setAlignment(Pos.CENTER_LEFT);
        Label wordsLabel = new Label();
        wordsLabel.textProperty().bind(Text.bind("review.words"));
        HBox wordsRow = new HBox(16, wordsLabel, wordsChoice);

        setSpacing(16);
        setPadding(new Insets(20));
        setAlignment(Pos.TOP_CENTER);
        getChildren().addAll(topRow, wordsRow, card, buttons);
        // The card's messages and "Card 3 of 20" are set as it changes, so show them again in a new language.
        Text.languageProperty().addListener((observable, oldLanguage, newLanguage) -> {
            if (session != null) {
                refresh();
            }
        });
    }

    /** Called when the tab is opened; starts a fresh review if words were added or deleted. */
    void onShown() {
        if (deckChanged || session == null) {
            startNewSession();
        } else {
            refresh();
        }
    }

    private Deck selectedDeck() {
        return deckPicker.selectedDeck();
    }

    private void startNewSession() {
        session = new ReviewSession(cards, wordsChoice.words(cards, selectedDeck()));
        deckChanged = false;
        refresh();
    }

    private void reveal() {
        session.reveal();
        // Turning over a card is Home's "flashcards" Start here step.
        StartHere.remember(settings, StartHere.CARD_REVIEWED);
        refresh();
    }

    private void nextCard() {
        session.next();
        refresh();
    }

    private void handleKey(KeyEvent event) {
        if (session == null || session.isFinished() || event.getCode() != KeyCode.SPACE) {
            return;
        }
        if (session.isRevealed()) {
            nextCard();
        } else {
            reveal();
        }
        event.consume();
    }

    private void refresh() {
        if (session.size() == 0) {
            Deck deck = selectedDeck();
            boolean hasWords = cards.stream().anyMatch(DecksPane.wordsIn(deck));
            showMessageOnly(hasWords ? Text.get("review.allMastered", deck.name())
                    : deck.equals(DecksPane.ALL_WORDS) ? Text.get("review.noWords")
                    : Text.get("review.noWordsIn", deck.name()));
            setShown(restartButton, false);
            return;
        }
        if (session.isFinished()) {
            showMessageOnly(Text.get("review.done", session.size()));
            setShown(restartButton, true);
            restartButton.requestFocus();
            return;
        }

        Card card = session.currentCard();
        boolean revealed = session.isRevealed();
        progress.setText(Text.get("review.progress", session.currentNumber(), session.size()));
        word.setText(card.word());
        reading.setText(card.reading());
        meaning.setText(card.meaning());
        example.setText(card.example());
        setShown(word, true);
        setShown(reading, revealed && card.hasReading());
        setShown(listenRow, revealed);
        setShown(meaning, revealed);
        setShown(example, revealed && card.hasExample());
        setShown(message, false);
        setShown(showAnswerButton, !revealed);
        setShown(nextButton, revealed);
        setShown(restartButton, false);
        (revealed ? nextButton : showAnswerButton).requestFocus();
    }

    private void showMessageOnly(String text) {
        progress.setText("");
        message.setText(text);
        setShown(message, true);
        for (Node node : new Node[] {word, reading, listenRow, meaning, example, showAnswerButton, nextButton}) {
            setShown(node, false);
        }
    }

    /** Shows or hides a node, and removes hidden nodes from the layout so they leave no gap. */
    private static void setShown(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }
}
