package com.matt.flashcards;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import java.util.function.Predicate;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.TextAlignment;

/**
 * The "Quiz" tab: choose a deck, how many questions, and which question types, then answer each
 * question by picking one of four choices, and finally see the score and the words that were
 * missed. The app checks the answers, and quizzes are the only thing that changes a word's label;
 * a wrong answer can be counted as right if the user says the quiz was unfair.
 */
class QuizPane extends StackPane {

    private static final int DEFAULT_QUESTIONS = 10;
    private static final int QUESTION_STEP = 10;

    private final WordBank wordBank;
    private final CompletableFuture<JapaneseDictionary> dictionary;
    private final ObservableList<Card> cards;
    private final Random random = new Random();
    private DistractorPicker picker;
    private QuizSession session;
    private boolean wordsChanged = false;
    /** Whether the quiz running is on sound-alikes and look-alikes: meaning and reading shown, Japanese choices. */
    private boolean alikeQuiz;
    private final VBox typeChoices = new VBox(6);

    // Setup screen
    private final VBox setupView = new VBox(16);
    private final ScrollPane setupScroll = new ScrollPane(setupView);
    private final DeckPicker deckPicker;
    private final WordsChoice wordsChoice;
    private final TextField countField = new TextField();
    private final Label countOutOf = new Label();
    private final CheckBox allTypesBox = new CheckBox();
    private final Map<QuestionType, CheckBox> typeBoxes = new EnumMap<>(QuestionType.class);
    private final ComboBox<QuizSession.Order> orderPicker = new ComboBox<>();
    private final Label setupMessage = new Label();
    private final Button startButton = Text.button("quiz.start");

    // Question screen
    private final VBox questionView = new VBox(16);
    private final Label questionNumber = new Label();
    private final Label scoreLabel = new Label();
    private final ProgressBar quizProgress = new ProgressBar(0);
    private final Label instruction = new Label();
    private final Label promptLabel = new Label();
    private final Label readingLabel = new Label();
    /** Holds the 🔊 button; shown only after answering, so hearing the word can't give the answer away. */
    private final HBox listenRow = new HBox();
    private final JapaneseSpeaker speaker;
    private final List<Button> choiceButtons = new ArrayList<>();
    private final Label afterAnswer = new Label();
    private final Button nextButton = new Button();
    private final Button countAsRightButton = Text.button("quiz.countAsRight");

    // Results screen
    private final VBox resultsView = new VBox(12);
    private final Label resultsScore = new Label();
    private final Label resultsProgress = new Label();
    private final VBox missedList = new VBox(0);
    private final Label missedTitle = new Label();
    private final Button missedOnlyButton = Text.button("quiz.missedOnly");

    private Deck quizDeck = DecksPane.ALL_WORDS;
    private int percentBefore;

    /** Which grammar questions a grammar quiz uses. */
    private enum GrammarScope {
        N5,
        N4,
        BOTH,
        FINISHED;

        @Override
        public String toString() {
            return Text.get("grammarScope." + name().toLowerCase(Locale.ROOT));
        }
    }

    // Words or grammar: the Quiz page quizzes either.
    private final ToggleButton wordsMode = new ToggleButton();
    private final ToggleButton grammarMode = new ToggleButton();
    private final VBox wordOptions = new VBox(16);
    private final VBox grammarOptions = new VBox(14);
    private final ComboBox<GrammarScope> grammarScope = new ComboBox<>();
    private final TextField grammarCountField = new TextField(String.valueOf(DEFAULT_QUESTIONS));
    private final Label grammarCountOutOf = new Label();
    private final GrammarProgress grammarProgress;
    /** Opens a lesson on the Grammar page, from the grammar quiz's results. */
    private final Consumer<GrammarLesson> openLesson;
    private GrammarGuide grammarGuide;
    private GrammarQuizView grammarQuiz;

    QuizPane(WordBank wordBank, CompletableFuture<JapaneseDictionary> dictionary, JapaneseSpeaker speaker,
            GrammarProgress grammarProgress, AppSettings settings, Consumer<GrammarLesson> openLesson) {
        wordsChoice = new WordsChoice(settings.wordsToWorkOnProperty(), true);
        this.openLesson = openLesson;
        this.grammarProgress = grammarProgress;
        try {
            grammarGuide = GrammarGuide.load();
        } catch (IOException e) {
            // Grammar quizzes just aren't offered; the words quiz still works.
            grammarGuide = null;
        }
        this.speaker = speaker;
        this.dictionary = dictionary;
        this.wordBank = wordBank;
        this.cards = wordBank.cards();
        deckPicker = new DeckPicker(wordBank.decks());
        cards.addListener((ListChangeListener<Card>) change -> {
            while (change.next()) {
                // A quiz remembers words by position, so adding or deleting words ends it.
                if (!change.wasReplaced() && (change.wasAdded() || change.wasRemoved())) {
                    wordsChanged = true;
                }
            }
        });

        buildSetupView();
        buildQuestionView();
        buildResultsView();
        // Indexing the dictionary for quiz choices takes a moment, so it's done in the background;
        // "Sound-alikes and look-alikes" needs it to know which words have one.
        dictionary.thenApply(loaded -> new DistractorPicker(loaded.forQuiz()))
                .thenAccept(ready -> Platform.runLater(() -> {
                    if (picker == null) {
                        picker = ready;
                    }
                    wordsChoice.setAlikeTest(picker::hasTrueAlike);
                }));
        addEventFilter(KeyEvent.KEY_PRESSED, this::handleKey);

        setPadding(new Insets(20));
        getChildren().addAll(setupScroll, questionView, resultsView);
        showOnly(setupView);
        countField.setText(String.valueOf(DEFAULT_QUESTIONS));
        fitCountToDeck();
        updateSetup();
        // The setup's counts and problems, and a question's header, are written as they change.
        Text.languageProperty().addListener((observable, oldLanguage, newLanguage) -> {
            // The lessons' questions and titles come in the chosen language.
            try {
                grammarGuide = GrammarGuide.load();
            } catch (IOException e) {
                grammarGuide = null;
            }
            if (setupScroll.isVisible()) {
                updateSetup();
            } else if (questionView.isVisible() && session != null && !session.isFinished()) {
                showQuestionHeader();
            }
        });
    }

    /** Called when the tab is opened; returns to setup if words were added or deleted mid-quiz. */
    void onShown() {
        if (wordsChanged && session != null && !setupScroll.isVisible()) {
            session = null;
            showOnly(setupView);
            updateSetup();
            showSetupProblem(Text.get("quiz.wordsChanged"));
        } else if (setupScroll.isVisible()) {
            fitCountToDeck();
            updateSetup();
        }
        wordsChanged = false;
    }

    /**
     * Fills in the usual number of questions if the box is empty or not a number. Not done while
     * typing, so a number being typed isn't changed under the user's fingers.
     */
    private void fitCountToDeck() {
        int count = typedCount();
        if (count < 1 || count > QuizSession.MAX_QUESTIONS) {
            countField.setText(String.valueOf(DEFAULT_QUESTIONS));
        }
    }

    private void buildSetupView() {
        HBox title = PageTitle.of(NavMenu.Page.QUIZ, "deck-title");

        countField.setPrefColumnCount(4);
        countField.textProperty().addListener((observable, oldText, newText) -> updateSetup());
        countField.setOnAction(event -> startButton.fire());
        Button minusButton = new Button("−10");
        minusButton.setOnAction(event -> changeCount(-QUESTION_STEP));
        Button plusButton = new Button("+10");
        plusButton.setOnAction(event -> changeCount(QUESTION_STEP));
        Button allButton = Text.button("quiz.all");
        allButton.setOnAction(event -> countField.setText(String.valueOf(deckSize())));
        countOutOf.getStyleClass().add("progress");
        HBox countRow = new HBox(6, minusButton, countField, plusButton, allButton, countOutOf);
        countRow.setAlignment(Pos.CENTER_LEFT);

        allTypesBox.textProperty().bind(Text.bind("quiz.allTypes"));
        typeChoices.getChildren().add(allTypesBox);
        for (QuestionType type : QuestionType.values()) {
            CheckBox box = new CheckBox();
            box.textProperty().bind(Text.bind("questionType." + type.name().toLowerCase(Locale.ROOT)));
            box.setSelected(type == QuestionType.PICK_MEANING);
            box.setOnAction(event -> {
                allTypesBox.setSelected(selectedTypes().size() == QuestionType.values().length);
                updateSetup();
            });
            typeBoxes.put(type, box);
            typeChoices.getChildren().add(box);
        }
        allTypesBox.setOnAction(event -> {
            typeBoxes.values().forEach(box -> box.setSelected(allTypesBox.isSelected()));
            updateSetup();
        });

        orderPicker.getItems().setAll(QuizSession.Order.values());
        Text.redrawOnSwitch(orderPicker);
        orderPicker.setValue(QuizSession.Order.WEAKEST_FIRST);
        deckPicker.setOnDeckChanged(() -> {
            fitCountToDeck();
            updateSetup();
        });

        Label typesLabel = Text.label("quiz.questionTypes");
        GridPane.setValignment(typesLabel, VPos.TOP);
        GridPane options = new GridPane();
        options.setHgap(16);
        options.setVgap(14);
        // The labels keep their full width; the choices beside them wrap instead.
        ColumnConstraints labelColumn = new ColumnConstraints();
        labelColumn.setMinWidth(Region.USE_PREF_SIZE);
        options.getColumnConstraints().add(labelColumn);
        wordsChoice.setOnChanged(this::updateSetup);
        options.addRow(0, Text.label("quiz.deck"), deckPicker);
        Label wordsLabel = Text.label("quiz.wordsToQuiz");
        GridPane.setValignment(wordsLabel, VPos.TOP);
        options.addRow(1, wordsLabel, wordsChoice);
        options.addRow(2, Text.label("quiz.questions"), countRow);
        options.addRow(3, typesLabel, typeChoices);
        options.addRow(4, Text.label("quiz.focusOn"), orderPicker);

        Label explanation = Text.label("quiz.explanation");
        explanation.setWrapText(true);
        // Keeps all its lines even when the setup options above take more room.
        explanation.setMinHeight(Region.USE_PREF_SIZE);
        setupMessage.setWrapText(true);

        startButton.getStyleClass().add("primary");
        startButton.setOnAction(event -> {
            if (!updateSetup()) {
                return;
            }
            if (grammarMode.isSelected()) {
                startGrammarQuiz();
            } else {
                startQuiz(chosenCardIndices());
            }
        });

        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);
        Label credit = Text.label("quiz.credit");
        credit.getStyleClass().add("progress");
        credit.setWrapText(true);

        ToggleGroup modes = new ToggleGroup();
        wordsMode.setToggleGroup(modes);
        grammarMode.setToggleGroup(modes);
        wordsMode.setSelected(true);
        wordsMode.textProperty().bind(Text.bind("quiz.words"));
        grammarMode.textProperty().bind(Text.bind("quiz.grammar"));
        for (ToggleButton mode : List.of(wordsMode, grammarMode)) {
            mode.getStyleClass().add("mode-choice");
            // One is always chosen: clicking the chosen one again keeps it.
            mode.setOnAction(event -> {
                mode.setSelected(true);
                showMode();
            });
        }
        grammarMode.setDisable(grammarGuide == null);
        HBox modeRow = new HBox(12, wordsMode, grammarMode);
        buildGrammarOptions();
        wordOptions.getChildren().addAll(options, explanation);

        setupView.getChildren().addAll(
                title, modeRow, wordOptions, grammarOptions, setupMessage, startButton, spacer, credit);
        showMode();
        setupView.setMaxWidth(760);
        // The setup scrolls when it's taller than the window (more choices, mix-up pairs) instead of
        // being cut off; when it's shorter, it fills the page so Start and the credit stay in place.
        setupScroll.setFitToWidth(true);
        setupScroll.setFitToHeight(true);
        setupScroll.getStyleClass().add("plain-scroll");
        StackPane.setAlignment(setupScroll, Pos.TOP_LEFT);
    }

    private void buildQuestionView() {
        Region headerSpacer = new Region();
        HBox.setHgrow(headerSpacer, Priority.ALWAYS);
        questionNumber.getStyleClass().add("progress");
        scoreLabel.getStyleClass().add("progress");
        HBox header = new HBox(10, questionNumber, InfoHint.forKey("quiz.hint"),
                headerSpacer, scoreLabel);
        header.setAlignment(Pos.CENTER_LEFT);
        quizProgress.setMaxWidth(Double.MAX_VALUE);
        quizProgress.getStyleClass().add("deck-progress");

        instruction.getStyleClass().add("progress");
        promptLabel.setWrapText(true);
        readingLabel.getStyleClass().add("card-reading");
        listenRow.getChildren().add(ListenButton.of(speaker, () -> session == null || session.isFinished() ? ""
                : ListenButton.speakable(session.currentCard().word(), session.currentCard().reading())));
        listenRow.setAlignment(Pos.CENTER);
        // The reading and 🔊 share one line, so the card fits the window with the answer text below.
        HBox readingRow = new HBox(10, readingLabel, listenRow);
        readingRow.setAlignment(Pos.CENTER);
        VBox promptBox = new VBox(6, instruction, promptLabel, readingRow);
        promptBox.setAlignment(Pos.CENTER);

        GridPane choices = new GridPane();
        choices.setHgap(12);
        choices.setVgap(12);
        for (int column = 0; column < 2; column++) {
            ColumnConstraints half = new ColumnConstraints();
            half.setPercentWidth(50);
            choices.getColumnConstraints().add(half);
        }
        for (int i = 0; i < QuizSession.WRONG_CHOICES + 1; i++) {
            int choice = i;
            Button button = new Button();
            button.getStyleClass().add("quiz-choice");
            button.setMaxWidth(Double.MAX_VALUE);
            button.setMaxHeight(Double.MAX_VALUE);
            button.setWrapText(true);
            // Taller after answering, with the details line, rather than cutting it off with "…".
            button.setMinHeight(Region.USE_PREF_SIZE);
            button.setOnAction(event -> answer(choice));
            choiceButtons.add(button);
            choices.add(button, i % 2, i / 2);
        }

        afterAnswer.setWrapText(true);
        // Tall enough for both its lines (the result, then the example) instead of ending in "…".
        afterAnswer.setMinHeight(Region.USE_PREF_SIZE);
        afterAnswer.setTextAlignment(TextAlignment.CENTER);
        afterAnswer.getStyleClass().add("progress");
        nextButton.getStyleClass().add("primary");
        nextButton.setOnAction(event -> nextQuestion());
        countAsRightButton.getStyleClass().add("count-as-right");
        countAsRightButton.setOnAction(event -> countAsRight());
        HBox afterAnswerButtons = new HBox(12, nextButton, countAsRightButton);
        afterAnswerButtons.setAlignment(Pos.CENTER);

        VBox card = new VBox(20, promptBox, choices, afterAnswer, afterAnswerButtons);
        card.getStyleClass().add("flashcard");
        card.setAlignment(Pos.CENTER);
        VBox.setVgrow(card, Priority.ALWAYS);

        questionView.getChildren().addAll(header, quizProgress, card);
    }

    private void buildResultsView() {
        resultsScore.getStyleClass().add("deck-title");
        resultsProgress.getStyleClass().add("progress");
        missedTitle.getStyleClass().add("section-title");

        Button againButton = Text.button("quiz.again");
        againButton.getStyleClass().add("primary");
        againButton.setOnAction(event -> startQuiz(chosenCardIndices()));
        missedOnlyButton.setOnAction(event -> startQuiz(missedIndices()));
        Button setupButton = Text.button("quiz.backToSetup");
        setupButton.setOnAction(event -> {
            showOnly(setupView);
            updateSetup();
        });

        VBox resultsContent = new VBox(12, resultsScore, resultsProgress, missedTitle, missedList,
                new HBox(12, againButton, missedOnlyButton, setupButton));
        // A long list of missed words scrolls instead of running off the bottom of the window.
        ScrollPane resultsScroll = new ScrollPane(resultsContent);
        resultsScroll.setFitToWidth(true);
        resultsScroll.getStyleClass().add("plain-scroll");
        VBox.setVgrow(resultsScroll, Priority.ALWAYS);
        resultsView.getChildren().add(resultsScroll);
        resultsView.setMaxWidth(760);
        StackPane.setAlignment(resultsView, Pos.TOP_LEFT);
    }

    /** How many words the quiz can ask about: the deck's, or only its next words. */
    private int deckSize() {
        return (int) cards.stream().filter(quizWords()).count();
    }

    private Predicate<Card> quizWords() {
        return wordsChoice.words(cards, deckPicker.selectedDeck());
    }

    /** The number typed in the questions box, or -1 if it isn't a whole number. */
    private int typedCount() {
        try {
            return Integer.parseInt(countField.getText().strip());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Adds {@code step} (or takes it away) from the number of questions, keeping it in range. */
    private void changeCount(int step) {
        int current = Math.max(typedCount(), 0);
        int changed = Math.clamp(current + step, 1, QuizSession.MAX_QUESTIONS);
        countField.setText(String.valueOf(changed));
    }

    private List<QuestionType> selectedTypes() {
        return typeBoxes.entrySet().stream()
                .filter(entry -> entry.getValue().isSelected())
                .map(Map.Entry::getKey)
                .toList();
    }

    /**
     * Checks the setup choices, shows how many words the deck has or what needs fixing, and
     * enables Start only when a quiz can begin.
     *
     * @return whether a quiz can start with these choices
     */
    private boolean updateSetup() {
        if (grammarMode.isSelected()) {
            return updateGrammarSetup();
        }
        Deck deck = deckPicker.selectedDeck();
        int size = deckSize();
        int count = typedCount();
        wordsChoice.listMixUps(cards, deck);
        // Sound-alike questions always show the meaning and reading and ask for the Japanese word.
        typeChoices.setDisable(wordsChoice.isAlikes());
        String words = Text.count("count.words", size);
        String hasWords = wordsChoice.isMixUps() ? Text.get("quiz.has.mixUps", words)
                : wordsChoice.isAlikes() ? Text.get("quiz.has.alikes", words)
                : wordsChoice.isWorkOn() ? Text.get("quiz.has.workOn", words) : Text.get("quiz.has.deck", words);
        countOutOf.setText(Text.get(count > size && size > 0 ? "quiz.outOfRepeat" : "quiz.outOf", hasWords));
        String problem = null;
        if (wordsChoice.isAlikes() && !wordsChoice.canFindAlikes()) {
            problem = Text.get("quiz.loadingAlikes");
        } else if (size == 0 && wordsChoice.isAlikes()) {
            problem = Text.get("quiz.noAlikes", deck.name());
        } else if (size == 0 && wordsChoice.isMixUps()) {
            problem = Text.get("quiz.noMixUps", deck.name());
        } else if (size == 0 && wordsChoice.isWorkOn() && cards.stream().anyMatch(DecksPane.wordsIn(deck))) {
            problem = Text.get("quiz.allMastered", deck.name());
        } else if (size == 0) {
            problem = Text.get("quiz.noWords", deck.name());
        } else if (count < 1 || count > QuizSession.MAX_QUESTIONS) {
            problem = Text.get("quiz.countRange", QuizSession.MAX_QUESTIONS);
        } else if (selectedTypes().isEmpty() && !wordsChoice.isAlikes()) {
            problem = Text.get("quiz.chooseType");
        }
        startButton.setDisable(problem != null);
        if (problem != null) {
            showSetupProblem(problem);
            return false;
        }
        setupMessage.getStyleClass().remove("error");
        setupMessage.setText("");
        return true;
    }

    // ---------- Grammar quizzes ----------

    private void buildGrammarOptions() {
        grammarScope.getItems().setAll(GrammarScope.values());
        Text.redrawOnSwitch(grammarScope);
        grammarScope.setValue(GrammarScope.N5);
        grammarScope.setOnAction(event -> updateSetup());
        grammarCountField.setPrefColumnCount(4);
        grammarCountField.textProperty().addListener((observable, oldText, newText) -> updateSetup());
        grammarCountField.setOnAction(event -> startButton.fire());
        Button minus = new Button("−10");
        minus.setOnAction(event -> changeGrammarCount(-QUESTION_STEP));
        Button plus = new Button("+10");
        plus.setOnAction(event -> changeGrammarCount(QUESTION_STEP));
        Button all = Text.button("quiz.all");
        all.setOnAction(event -> grammarCountField.setText(String.valueOf(grammarQuestions().size())));
        grammarCountOutOf.getStyleClass().add("progress");
        HBox countRow = new HBox(6, minus, grammarCountField, plus, all, grammarCountOutOf);
        countRow.setAlignment(Pos.CENTER_LEFT);

        GridPane options = new GridPane();
        options.setHgap(16);
        options.setVgap(14);
        options.addRow(0, Text.label("quiz.questionsFrom"), grammarScope);
        options.addRow(1, Text.label("quiz.questions"), countRow);
        Label explanation = Text.label("quiz.grammarExplanation");
        explanation.setWrapText(true);
        grammarOptions.getChildren().addAll(options, explanation);
    }

    /** Shows the options for words or for grammar, whichever is chosen. */
    private void showMode() {
        setShown(wordOptions, wordsMode.isSelected());
        setShown(grammarOptions, grammarMode.isSelected());
        updateSetup();
    }

    /** The lessons the chosen grammar scope covers. */
    private List<GrammarLesson> grammarLessons() {
        if (grammarGuide == null) {
            return List.of();
        }
        return switch (grammarScope.getValue()) {
            case N5 -> grammarGuide.levels().getFirst().lessons();
            case N4 -> grammarGuide.levels().get(1).lessons();
            case BOTH -> grammarGuide.allLessons();
            case FINISHED -> grammarGuide.allLessons().stream().filter(grammarProgress::isFinished).toList();
        };
    }

    private List<GrammarPractice.Item> grammarQuestions() {
        return GrammarPractice.allQuestions(grammarLessons());
    }

    private int typedGrammarCount() {
        try {
            return Integer.parseInt(grammarCountField.getText().strip());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private void changeGrammarCount(int step) {
        int available = Math.max(grammarQuestions().size(), 1);
        grammarCountField.setText(String.valueOf(Math.clamp(Math.max(typedGrammarCount(), 0) + step, 1, available)));
    }

    /** Like {@link #updateSetup()}, for a grammar quiz. */
    private boolean updateGrammarSetup() {
        int available = grammarQuestions().size();
        int count = typedGrammarCount();
        grammarCountOutOf.setText(Text.get("quiz.grammarAvailable", available));
        String problem = null;
        if (grammarGuide == null) {
            problem = Text.get("quiz.grammarUnavailable");
        } else if (available == 0) {
            problem = Text.get("quiz.noFinishedLessons");
        } else if (count < 1 || count > available) {
            problem = Text.get("quiz.countRange", available);
        }
        startButton.setDisable(problem != null);
        if (problem != null) {
            showSetupProblem(problem);
            return false;
        }
        setupMessage.getStyleClass().remove("error");
        setupMessage.setText("");
        return true;
    }

    private void startGrammarQuiz() {
        List<GrammarPractice.Item> questions = GrammarPractice.quiz(grammarLessons(), typedGrammarCount(), random);
        if (questions.isEmpty()) {
            return;
        }
        if (grammarQuiz != null) {
            getChildren().remove(grammarQuiz);
        }
        JapaneseDictionary loaded = dictionary.getNow(null);
        SentenceWords words = loaded == null ? null : loaded.sentenceWords();
        grammarQuiz = new GrammarQuizView(questions, words, openLesson, right -> {
            // Grammar answers count as practice for the chart on Home, not toward word labels.
            wordBank.recordQuizAnswer(right);
            wordBank.save();
        }, this::startGrammarQuiz, () -> {
            showOnly(setupView);
            updateSetup();
        });
        grammarQuiz.setMaxWidth(900);
        StackPane.setAlignment(grammarQuiz, Pos.TOP_CENTER);
        getChildren().add(grammarQuiz);
        showOnly(grammarQuiz);
        grammarQuiz.requestFocus();
    }

    private void showSetupProblem(String problem) {
        setupMessage.setText(problem);
        if (!setupMessage.getStyleClass().contains("error")) {
            setupMessage.getStyleClass().add("error");
        }
    }

    private List<Integer> chosenCardIndices() {
        int count = Math.clamp(typedCount(), 1, QuizSession.MAX_QUESTIONS);
        return QuizSession.chooseCards(cards, quizWords(), count,
                orderPicker.getValue(), random);
    }

    private List<Integer> missedIndices() {
        return session.misses().stream().map(QuizSession.Miss::cardIndex).distinct().toList();
    }

    /** Starts a short quiz on just {@code card}, a question each way, as from the Stats page's most-missed word. */
    void quizOnWord(Card card) {
        int index = cards.indexOf(card);
        if (index < 0) {
            return;
        }
        chooseWordQuiz();
        alikeQuiz = false;
        begin(List.of(index, index), List.of(QuestionType.PICK_MEANING, QuestionType.PICK_WORD), false);
    }

    /** Starts a quiz on every word the user mixes up, as from the Stats page's mix-up card. */
    void quizMixUps() {
        chooseWordQuiz();
        deckPicker.setValue(DecksPane.ALL_WORDS);
        wordsChoice.chooseMixUps();
        if (updateSetup()) {
            startQuiz(chosenCardIndices());
        }
    }

    /** Switches the setup to a word quiz (not grammar), as a quiz started from another page is one. */
    private void chooseWordQuiz() {
        wordsMode.setSelected(true);
        showMode();
    }

    private void startQuiz(List<Integer> cardIndices) {
        alikeQuiz = wordsChoice.isAlikes();
        // Sound-alikes and look-alikes can only be told apart when the choices are Japanese.
        List<QuestionType> types = alikeQuiz ? List.of(QuestionType.PICK_WORD) : selectedTypes();
        begin(cardIndices, types, wordsChoice.isMixUps());
    }

    /**
     * Starts a quiz on the cards at {@code cardIndices}, asked in {@code types}; with
     * {@code mixUpsAsChoices}, each word's mix-ups are among its choices.
     */
    private void begin(List<Integer> cardIndices, List<QuestionType> types, boolean mixUpsAsChoices) {
        if (cardIndices.isEmpty() || types.isEmpty()) {
            showOnly(setupView);
            updateSetup();
            return;
        }
        if (picker == null) {
            try {
                // Usually loaded already; if the quiz starts within the first second, wait for it.
                picker = new DistractorPicker(dictionary.join().forQuiz());
            } catch (CompletionException e) {
                showOnly(setupView);
                showSetupProblem(Text.get("quiz.dictionaryProblem"));
                return;
            }
        }
        quizDeck = deckPicker.selectedDeck();
        percentBefore = percentLearned(quizDeck);
        // A quiz on mix-ups puts the word each one was mixed up with among its choices.
        session = new QuizSession(cards, cardIndices, types, picker, random, mixUpsAsChoices);
        wordsChanged = false;
        showOnly(questionView);
        showQuestion();
    }

    private void showQuestion() {
        QuizSession.Question question = session.currentQuestion();
        Card card = session.currentCard();
        boolean pickMeaning = question.type() == QuestionType.PICK_MEANING;
        showQuestionHeader();
        quizProgress.setProgress((double) (session.currentNumber() - 1) / session.size());

        promptLabel.setText(pickMeaning ? card.word() : card.meaning());
        promptLabel.getStyleClass().removeAll("card-word", "card-prompt-meaning");
        promptLabel.getStyleClass().add(pickMeaning ? "card-word" : "card-prompt-meaning");
        readingLabel.setText(card.reading());
        // With the reading given, the question is which of the words that sound (or look) alike it is.
        setShown(readingLabel, alikeQuiz && card.hasReading());
        setShown(listenRow, false);

        for (int i = 0; i < choiceButtons.size(); i++) {
            Button button = choiceButtons.get(i);
            boolean exists = i < question.choices().size();
            setShown(button, exists);
            button.getStyleClass().removeAll(
                    "choice-right", "choice-wrong", "choice-faded", "japanese-choice");
            if (!pickMeaning) {
                button.getStyleClass().add("japanese-choice");
            }
            if (exists) {
                button.setGraphic(null);
                button.setText((i + 1) + "   " + question.choiceText(i));
            }
        }
        setShown(afterAnswer, false);
        setShown(nextButton, false);
        setShown(countAsRightButton, false);
        requestFocus();
    }

    /** The question's number, the score, and what the question asks. */
    private void showQuestionHeader() {
        boolean pickMeaning = session.currentQuestion().type() == QuestionType.PICK_MEANING;
        questionNumber.setText(Text.get("quiz.questionNumber", session.currentNumber(), session.size()));
        scoreLabel.setText(Text.get("quiz.score", session.score(), session.answeredCount()));
        instruction.setText(pickMeaning ? Text.get("quiz.whatMeans")
                : alikeQuiz ? Text.get("quiz.whichWord") : Text.get("quiz.whichJapanese"));
    }

    private void answer(int choice) {
        if (session == null || session.isFinished() || session.isAnswered()
                || choice >= session.currentQuestion().choices().size()) {
            return;
        }
        boolean right = session.answer(choice);
        wordBank.recordQuizAnswer(right);
        wordBank.save();
        QuizSession.Question question = session.currentQuestion();
        for (int i = 0; i < question.choices().size(); i++) {
            Button button = choiceButtons.get(i);
            if (i == question.rightChoice()) {
                button.getStyleClass().add("choice-right");
            } else if (i == choice) {
                button.getStyleClass().add("choice-wrong");
            } else {
                button.getStyleClass().add("choice-faded");
            }
            // Now that it's answered, show the rest of each choice, so wrong choices teach too; in a
            // sound-alike quiz, also why each wrong one was there ("same sound", "looks alike").
            String why = alikeQuiz && i != question.rightChoice()
                    ? picker.likeness(session.currentCard(), question.choices().get(i)) : "";
            Label shown = new Label((i + 1) + "   " + question.choiceText(i));
            // Smaller than the choice itself, which may be a big Japanese word.
            Label more = new Label(details(question.type(), question.choices().get(i))
                    + (why.isEmpty() ? "" : "  ·  " + why));
            more.getStyleClass().add("choice-details");
            more.setWrapText(true);
            button.setText("");
            button.setGraphic(new VBox(4, shown, more));
        }
        setShown(listenRow, true);
        setShown(readingLabel, (question.type() == QuestionType.PICK_MEANING || alikeQuiz)
                && session.currentCard().hasReading());
        showAfterAnswer(Text.get(right ? "quiz.right" : "quiz.notQuite"));
        setShown(nextButton, true);
        setShown(countAsRightButton, session.canCountAsRight());
        quizProgress.setProgress((double) session.answeredCount() / session.size());
        nextButton.setText(Text.get(session.currentNumber() == session.size() ? "quiz.seeResults" : "quiz.next"));
        requestFocus();
    }

    /** The parts of a choice its button didn't show: the word and reading, or reading and meaning. */
    private static String details(QuestionType type, QuizChoice choice) {
        if (type == QuestionType.PICK_MEANING) {
            return choice.wordWithReading();
        }
        boolean hasReading = !choice.reading().isEmpty() && !choice.reading().equals(choice.word());
        return (hasReading ? choice.reading() + " · " : "") + choice.meaning();
    }

    /** Counts the current wrong answer as right, after the user says the quiz was unfair. */
    private void countAsRight() {
        if (session == null || session.isFinished() || !session.canCountAsRight()) {
            return;
        }
        session.countAsRight();
        wordBank.recordCountedAsRight();
        wordBank.save();
        setShown(countAsRightButton, false);
        showAfterAnswer(Text.get("quiz.countedRight"));
        requestFocus();
    }

    /** Shows the example, the word's new label, and the score after a question is answered. */
    private void showAfterAnswer(String result) {
        Card card = session.currentCard();
        // The example gets a line of its own, so "Not quite." doesn't run straight into it.
        String example = card.hasExample() ? "\n" + Text.get("quiz.example", card.example()) : "";
        afterAnswer.setText(Text.get("quiz.isNow", result, card.word(), card.label()) + example);
        setShown(afterAnswer, true);
        scoreLabel.setText(Text.get("quiz.score", session.score(), session.answeredCount()));
    }

    private void nextQuestion() {
        if (session == null || !session.isAnswered()) {
            return;
        }
        session.next();
        if (session.isFinished()) {
            showResults();
        } else {
            showQuestion();
        }
    }

    /** How a deck's progress changed in a quiz, such as "Core 2000: 3% learned, up from 1%". */
    static String progressChange(String deckName, int percentBefore, int percentAfter) {
        if (percentAfter == percentBefore) {
            return Text.get("quiz.progressSame", deckName, percentAfter);
        }
        return Text.get(percentAfter > percentBefore ? "quiz.progressUp" : "quiz.progressDown", deckName, percentAfter,
                percentBefore);
    }

    private void showResults() {
        int score = session.score();
        int total = session.size();
        int percent = Math.round(100f * score / total);
        resultsScore.setText(Text.get("quiz.resultsScore", score, total, percent));
        int percentAfter = percentLearned(quizDeck);
        resultsProgress.setText(progressChange(quizDeck.name(), percentBefore, percentAfter));

        missedList.getChildren().clear();
        List<QuizSession.Miss> misses = session.misses();
        for (QuizSession.Miss miss : misses) {
            Card card = cards.get(miss.cardIndex());
            Label word = new Label(card.summary());
            QuizChoice picked = miss.picked();
            Label pickedLabel = new Label(Text.get("quiz.youPicked", picked.wordWithReading(), picked.meaning()));
            pickedLabel.getStyleClass().add("error");
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            HBox row = new HBox(12, word, spacer, pickedLabel);
            row.getStyleClass().add("missed-row");
            missedList.getChildren().add(row);
        }
        missedTitle.setText(Text.get(misses.isEmpty() ? "quiz.noMistakes" : "quiz.missed"));
        setShown(missedList, !misses.isEmpty());
        setShown(missedOnlyButton, !misses.isEmpty());
        showOnly(resultsView);
    }

    private void handleKey(KeyEvent event) {
        if (!questionView.isVisible() || session == null || session.isFinished()) {
            return;
        }
        int choice = switch (event.getCode()) {
            case DIGIT1, NUMPAD1 -> 0;
            case DIGIT2, NUMPAD2 -> 1;
            case DIGIT3, NUMPAD3 -> 2;
            case DIGIT4, NUMPAD4 -> 3;
            default -> -1;
        };
        if (choice >= 0 && !session.isAnswered()) {
            answer(choice);
            event.consume();
        } else if (event.getCode() == KeyCode.ENTER && session.isAnswered()) {
            nextQuestion();
            event.consume();
        }
    }

    private int percentLearned(Deck deck) {
        return DeckProgress.of(cards.stream().filter(DecksPane.wordsIn(deck)).toList()).percentLearned();
    }

    private void showOnly(Node view) {
        // The setup view sits inside its scroll area, which is what's shown or hidden.
        Node shown = view == setupView ? setupScroll : view;
        for (Node child : getChildren()) {
            setShown(child, child == shown);
        }
    }

    /** Shows or hides a node, and removes hidden nodes from the layout so they leave no gap. */
    private static void setShown(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }
}
