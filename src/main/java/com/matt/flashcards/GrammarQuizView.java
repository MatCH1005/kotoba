package com.matt.flashcards;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * A grammar quiz on the Quiz page, in the same style as the word quiz: one question at a time
 * with four choices (click or press 1–4, Enter for the next), then the results with what was
 * missed. Each question says which lesson it's from, and questions that aren't in the lesson's
 * Check are marked "New question". It never changes word labels or finished lessons.
 */
class GrammarQuizView extends VBox {

    /** One question the user got wrong, and what they picked. */
    private record Miss(GrammarPractice.Item item, String picked) {
    }

    private final List<GrammarPractice.Item> questions;
    private final Consumer<Boolean> onAnswered;
    private final Runnable onAgain;
    private final Runnable onBackToSetup;
    private final Random random = new Random();
    private final List<Miss> misses = new ArrayList<>();
    private int current;
    private int score;
    private boolean answered;

    private final Label questionNumber = new Label();
    private final Label scoreLabel = new Label();
    private final ProgressBar progress = new ProgressBar(0);
    private final Label source = new Label();
    private final Label newTag = Text.label("grammarQuiz.newQuestion");
    private final Label prompt = new Label();
    private final VBox promptReading = new VBox();
    private final SentenceWords words;
    private final Consumer<GrammarLesson> openLesson;
    private final Label hint = new Label();
    private final List<Button> choiceButtons = new ArrayList<>();
    private final Label explanation = new Label();
    private final Button nextButton = new Button();
    private List<Integer> order = List.of();
    private final VBox questionScreen;
    private final VBox resultsScreen = new VBox(12);

    /**
     * @param onAnswered hears whether each answer was right, for the practice record
     * @param onAgain starts a new grammar quiz with the same choices
     * @param onBackToSetup returns to the Quiz page's setup
     */
    GrammarQuizView(List<GrammarPractice.Item> questions, SentenceWords words, Consumer<GrammarLesson> openLesson,
            Consumer<Boolean> onAnswered, Runnable onAgain,
            Runnable onBackToSetup) {
        this.questions = List.copyOf(questions);
        this.words = words;
        this.openLesson = openLesson;
        this.onAnswered = onAnswered;
        this.onAgain = onAgain;
        this.onBackToSetup = onBackToSetup;

        questionNumber.getStyleClass().add("progress");
        scoreLabel.getStyleClass().add("progress");
        Region headerSpacer = new Region();
        HBox.setHgrow(headerSpacer, Priority.ALWAYS);
        HBox header = new HBox(10, questionNumber, InfoHint.forKey("grammarQuiz.hint"), headerSpacer, scoreLabel);
        header.setAlignment(Pos.CENTER_LEFT);
        progress.setMaxWidth(Double.MAX_VALUE);
        progress.getStyleClass().add("deck-progress");

        source.getStyleClass().add("progress");
        newTag.getStyleClass().add("new-question-tag");
        HBox sourceRow = new HBox(10, source, newTag);
        sourceRow.setAlignment(Pos.CENTER);
        prompt.getStyleClass().add("card-prompt-meaning");
        prompt.setWrapText(true);
        hint.getStyleClass().add("card-example");
        hint.setWrapText(true);
        promptReading.setAlignment(Pos.CENTER);
        VBox promptBox = new VBox(8, sourceRow, prompt, promptReading, hint);
        promptBox.setAlignment(Pos.CENTER);

        GridPane choices = new GridPane();
        choices.setHgap(12);
        choices.setVgap(12);
        for (int column = 0; column < 2; column++) {
            ColumnConstraints half = new ColumnConstraints();
            half.setPercentWidth(50);
            choices.getColumnConstraints().add(half);
        }
        for (int i = 0; i < 4; i++) {
            int position = i;
            Button button = new Button();
            button.getStyleClass().addAll("quiz-choice", "japanese-choice");
            button.setMaxWidth(Double.MAX_VALUE);
            button.setMaxHeight(Double.MAX_VALUE);
            button.setWrapText(true);
            button.setOnAction(event -> answer(position));
            choiceButtons.add(button);
            choices.add(button, i % 2, i / 2);
        }

        explanation.setWrapText(true);
        explanation.getStyleClass().add("lesson-text");
        nextButton.getStyleClass().add("primary");
        nextButton.setOnAction(event -> next());

        VBox card = new VBox(20, promptBox, choices, explanation, nextButton);
        card.getStyleClass().add("flashcard");
        card.setAlignment(Pos.CENTER);
        VBox.setVgrow(card, Priority.ALWAYS);
        questionScreen = new VBox(16, header, progress, card);
        VBox.setVgrow(questionScreen, Priority.ALWAYS);

        resultsScreen.setMaxWidth(760);
        setSpacing(16);
        addEventFilter(KeyEvent.KEY_PRESSED, this::handleKey);
        showQuestion();
    }

    private void showQuestion() {
        GrammarPractice.Item item = questions.get(current);
        GrammarLesson.Question question = item.question();
        answered = false;
        questionNumber.setText(Text.get("quiz.questionNumber", current + 1, questions.size()));
        scoreLabel.setText(Text.get("quiz.score", score, current));
        progress.setProgress((double) current / questions.size());
        source.setText(Text.get("grammarQuiz.from", item.lesson().title()));
        setShown(newTag, item.extra());
        prompt.setText(question.prompt());
        promptReading.getChildren().setAll(GrammarReadings.label(words, question.prompt()));
        hint.setText(question.hint().isBlank() ? "" : "\"" + question.hint() + "\"");
        setShown(hint, !question.hint().isBlank());

        order = question.shuffledOrder(random);
        for (int i = 0; i < choiceButtons.size(); i++) {
            Button button = choiceButtons.get(i);
            button.getStyleClass().removeAll("choice-right", "choice-wrong", "choice-faded");
            Label number = new Label(String.valueOf(i + 1));
            number.setMinWidth(Region.USE_PREF_SIZE);
            HBox content = new HBox(14, number, GrammarReadings.choice(words, question.choices().get(order.get(i))));
            content.setAlignment(Pos.CENTER_LEFT);
            content.setMouseTransparent(true);
            button.setText(null);
            button.setGraphic(content);
            button.setDisable(false);
        }
        setShown(explanation, false);
        setShown(nextButton, false);
        getChildren().setAll(questionScreen);
        requestFocus();
    }

    private void answer(int position) {
        if (answered) {
            return;
        }
        answered = true;
        GrammarPractice.Item item = questions.get(current);
        GrammarLesson.Question question = item.question();
        int rightPosition = order.indexOf(question.answer());
        boolean right = position == rightPosition;
        for (int i = 0; i < choiceButtons.size(); i++) {
            Button button = choiceButtons.get(i);
            button.getStyleClass().add(i == rightPosition ? "choice-right" : i == position ? "choice-wrong" : "choice-faded");
        }
        if (right) {
            score++;
        } else {
            misses.add(new Miss(item, question.choices().get(order.get(position))));
        }
        onAnswered.accept(right);
        explanation.setText(Text.get(right ? "quiz.right" : "quiz.notQuite") + " " + question.explanation());
        setShown(explanation, true);
        scoreLabel.setText(Text.get("quiz.score", score, current + 1));
        progress.setProgress((double) (current + 1) / questions.size());
        nextButton.setText(Text.get(current + 1 == questions.size() ? "quiz.seeResults" : "quiz.next"));
        setShown(nextButton, true);
        requestFocus();
    }

    private void next() {
        if (!answered) {
            return;
        }
        current++;
        if (current < questions.size()) {
            showQuestion();
        } else {
            showResults();
        }
    }

    private void showResults() {
        int percent = Math.round(100f * score / questions.size());
        Label total = new Label(Text.get("quiz.resultsScore", score, questions.size(), percent));
        total.getStyleClass().add("deck-title");
        Label missedTitle = new Label(Text.get(misses.isEmpty() ? "quiz.noMistakes" : "quiz.missed"));
        missedTitle.getStyleClass().add("section-title");
        VBox missedList = new VBox();
        for (Miss miss : misses) {
            GrammarLesson.Question question = miss.item().question();
            Label promptText = new Label(question.prompt()
                    + (question.hint().isBlank() ? "" : "  \"" + question.hint() + "\""));
            promptText.setWrapText(true);
            Label rightAnswer = new Label(Text.get("grammarQuiz.answer", question.choices().get(question.answer()),
                    miss.picked()));
            rightAnswer.setWrapText(true);
            Label why = new Label(question.explanation() + "  (" + miss.item().lesson().title() + ")");
            why.getStyleClass().add("progress");
            why.setWrapText(true);
            VBox row = new VBox(2, promptText, rightAnswer, why);
            row.getStyleClass().add("missed-row");
            missedList.getChildren().add(row);
        }
        Button again = Text.button("quiz.again");
        again.getStyleClass().add("primary");
        again.setOnAction(event -> onAgain.run());
        Button setup = Text.button("quiz.backToSetup");
        setup.setOnAction(event -> onBackToSetup.run());
        Label note = Text.label("grammarQuiz.note");
        note.getStyleClass().add("progress");
        note.setWrapText(true);
        VBox lessonLinks = new VBox(4);
        for (GrammarLesson lesson : misses.stream().map(miss -> miss.item().lesson()).distinct().toList()) {
            Hyperlink back = new Hyperlink(lesson.title() + " ↩");
            back.getStyleClass().add("web-link");
            back.setOnAction(event -> openLesson.accept(lesson));
            lessonLinks.getChildren().add(back);
        }
        Label lessonsTitle = Text.label("grammarQuiz.goOver");
        lessonsTitle.getStyleClass().add("section-title");
        boolean anyMissed = !misses.isEmpty();
        setShown(lessonsTitle, anyMissed);
        setShown(lessonLinks, anyMissed);
        resultsScreen.getChildren().setAll(total, note, missedTitle, missedList, lessonsTitle, lessonLinks,
                new HBox(12, again, setup));
        // A long list of misses scrolls instead of running off the bottom of the window.
        ScrollPane scroller = new ScrollPane(resultsScreen);
        scroller.setFitToWidth(true);
        scroller.getStyleClass().add("plain-scroll");
        VBox.setVgrow(scroller, Priority.ALWAYS);
        getChildren().setAll(scroller);
    }

    private void handleKey(KeyEvent event) {
        if (current >= questions.size()) {
            return;
        }
        int choice = switch (event.getCode()) {
            case DIGIT1, NUMPAD1 -> 0;
            case DIGIT2, NUMPAD2 -> 1;
            case DIGIT3, NUMPAD3 -> 2;
            case DIGIT4, NUMPAD4 -> 3;
            default -> -1;
        };
        if (choice >= 0 && !answered) {
            answer(choice);
            event.consume();
        } else if (event.getCode() == KeyCode.ENTER && answered) {
            next();
            event.consume();
        }
    }

    private static void setShown(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }
}
