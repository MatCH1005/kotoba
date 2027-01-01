package com.matt.flashcards;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * The "Grammar" page: a beginner grammar guide. Lessons are listed on the left, grouped by JLPT
 * level, with free resources at the end. Each lesson lists what it covers, explains each point
 * with examples (reading, romaji, English, 🔊), shows a short conversation, checks
 * understanding with five questions (all right marks it finished, ✓), gives writing practice
 * with example answers, and links to free sites to learn more.
 */
class GrammarPane extends VBox {

    /** One row in the lesson list: a level's heading, a lesson, or the resources page. */
    private sealed interface Entry permits LevelEntry, LessonEntry, ResourcesEntry {
    }

    private record LevelEntry(GrammarGuide.Level level) implements Entry {
    }

    private record LessonEntry(GrammarLesson lesson, int number) implements Entry {
    }

    private record ResourcesEntry() implements Entry {
    }

    private final GrammarProgress progress;
    private final JapaneseSpeaker speaker;
    private final Consumer<String> openInBrowser;
    private final WordBank wordBank;
    private final CompletableFuture<JapaneseDictionary> dictionary;
    private final Random random = new Random();
    private final ListView<Entry> lessonList = new ListView<>();
    private final VBox lessonView = new VBox(14);
    private final ScrollPane lessonScroll = new ScrollPane(lessonView);
    private final Label problem = new Label();
    private final LessonProgress lessonProgress = new LessonProgress();
    private GrammarGuide guide;
    private GrammarImmersion immersion = GrammarImmersion.none();

    /**
     * @param openInBrowser opens a web page in the user's browser
     * @param dictionary for finding the words in a sentence, to add them to a deck
     */
    GrammarPane(GrammarProgress progress, JapaneseSpeaker speaker, Consumer<String> openInBrowser,
            WordBank wordBank, CompletableFuture<JapaneseDictionary> dictionary) {
        this.wordBank = wordBank;
        this.dictionary = dictionary;
        this.progress = progress;
        this.speaker = speaker;
        this.openInBrowser = openInBrowser;

        Label subtitle = Text.label("gr.subtitle");
        subtitle.getStyleClass().add("progress");
        subtitle.setWrapText(true);
        // All of it shows, wrapping beside the Practice button instead of being cut off.
        subtitle.setMinHeight(Region.USE_PREF_SIZE);
        problem.getStyleClass().add("error");
        problem.setWrapText(true);
        setShown(problem, false);

        lessonList.getStyleClass().addAll("word-list", "lesson-list");
        lessonList.setCellFactory(list -> new EntryCell());
        lessonList.setPrefWidth(280);
        lessonList.setMinWidth(230);
        lessonList.getSelectionModel().selectedItemProperty().addListener((observable, before, entry) -> {
            switch (entry) {
                case LessonEntry lessonEntry -> showLesson(lessonEntry);
                case ResourcesEntry resources -> showResources();
                // A level's heading isn't a page; move on to its first lesson.
                case LevelEntry heading -> lessonList.getSelectionModel().selectNext();
                case null -> { }
            }
        });

        lessonView.setPadding(new Insets(4, 16, 24, 4));
        lessonScroll.setFitToWidth(true);
        lessonScroll.getStyleClass().add("plain-scroll");
        HBox.setHgrow(lessonScroll, Priority.ALWAYS);
        VBox.setVgrow(lessonScroll, Priority.ALWAYS);
        // The bar sits above the scrolling lesson, so it stays in view while reading and answering.
        VBox lessonColumn = new VBox(10, lessonProgress.view, lessonScroll);
        HBox.setHgrow(lessonColumn, Priority.ALWAYS);
        lessonScroll.vvalueProperty().addListener((observable, before, now) -> lessonProgress.updateReading());
        lessonView.heightProperty().addListener((observable, before, now) -> lessonProgress.updateReading());
        HBox body = new HBox(20, lessonList, lessonColumn);
        VBox.setVgrow(body, Priority.ALWAYS);

        setSpacing(12);
        setPadding(new Insets(20));
        Button practice = Text.button("gr.practice");
        practice.getStyleClass().add("primary");
        Tooltip practiceTip = new Tooltip();
        practiceTip.textProperty().bind(Text.bind("gr.practiceTip", GrammarPractice.QUESTIONS_PER_ROUND));
        practice.setTooltip(practiceTip);
        practice.setOnAction(event -> startPractice());
        practice.setMinWidth(Region.USE_PREF_SIZE);
        HBox.setHgrow(subtitle, Priority.ALWAYS);
        subtitle.setMaxWidth(Double.MAX_VALUE);
        HBox introRow = new HBox(16, subtitle, practice);
        introRow.setAlignment(Pos.CENTER_LEFT);
        getChildren().addAll(PageTitle.of(NavMenu.Page.GRAMMAR, "deck-title"), introRow, problem, body);
        load(null);
        // The lessons are written in the chosen language, so load them again, on the same page.
        Text.languageProperty().addListener((observable, oldLanguage, newLanguage) -> {
            Entry open = lessonList.getSelectionModel().getSelectedItem();
            setShown(problem, false);
            load(open);
        });
    }

    /**
     * Loads the lessons and lists them, then opens {@code reopen}'s lesson (or the free resources),
     * or, when it is null, the first lesson not finished yet.
     */
    private void load(Entry reopen) {
        try {
            guide = GrammarGuide.load();
        } catch (IOException e) {
            showProblem(Text.get("gr.loadFailed"));
            return;
        }
        // A missing match list only means no "Hear it for real" suggestions; the lessons still work.
        try {
            immersion = GrammarImmersion.load(ImmersionGuide.load());
        } catch (IOException e) {
            immersion = GrammarImmersion.none();
        }
        try {
            progress.load();
        } catch (IOException e) {
            showProblem(Text.get("gr.progressFailed"));
        }
        List<Entry> entries = new ArrayList<>();
        for (GrammarGuide.Level level : guide.levels()) {
            entries.add(new LevelEntry(level));
            for (int i = 0; i < level.lessons().size(); i++) {
                entries.add(new LessonEntry(level.lessons().get(i), i + 1));
            }
        }
        entries.add(new ResourcesEntry());
        lessonList.getItems().setAll(entries);
        if (reopen instanceof LessonEntry open) {
            openLesson(open.lesson().id());
            return;
        }
        if (reopen instanceof ResourcesEntry) {
            lessonList.getSelectionModel().select(entries.getLast());
            return;
        }
        // Open the first lesson not finished yet, so the page picks up where the user left off.
        entries.stream()
                .filter(entry -> entry instanceof LessonEntry lessonEntry && !progress.isFinished(lessonEntry.lesson()))
                .findFirst()
                .or(() -> entries.stream().filter(entry -> entry instanceof LessonEntry).findFirst())
                .ifPresent(lessonList.getSelectionModel()::select);
    }

    /** Whether the first lesson is finished, for Home's Start here steps; false if lessons didn't load. */
    boolean isFirstLessonFinished() {
        return guide != null && !guide.allLessons().isEmpty() && progress.isFinished(guide.allLessons().getFirst());
    }

    /** Shows the first lesson, the place to start learning grammar. */
    void openFirstLesson() {
        if (guide != null && !guide.allLessons().isEmpty()) {
            openLesson(guide.allLessons().getFirst().id());
        }
    }

    /** Opens the lesson with {@code id}, such as from the Quiz page's grammar results. */
    void openLesson(String id) {
        lessonEntry(id).ifPresent(entry -> {
            lessonList.getSelectionModel().select(entry);
            lessonList.scrollTo(entry);
        });
    }

    /** The dictionary's word splitter for readings, or null while the dictionary is still loading. */
    private SentenceWords sentenceWords() {
        JapaneseDictionary loaded = dictionary.getNow(null);
        return loaded == null ? null : loaded.sentenceWords();
    }

    private void showProblem(String message) {
        problem.setText(message);
        setShown(problem, true);
    }

    // ---------- One lesson ----------

    private void showLesson(LessonEntry entry) {
        GrammarLesson lesson = entry.lesson();
        GrammarGuide.Level level = levelOf(lesson);
        Label lessonNumber = new Label(Text.get("gr.lessonNumber", level.level(), entry.number())
                + (progress.isFinished(lesson) ? "  ·  " + Text.get("gr.finished") : ""));
        lessonNumber.getStyleClass().add("progress");
        Label title = new Label(lesson.title());
        title.getStyleClass().add("section-title");
        title.setWrapText(true);
        Label japaneseTitle = new Label(lesson.japaneseTitle());
        japaneseTitle.getStyleClass().add("title-japanese");
        HBox titleRow = new HBox(10, title, japaneseTitle);
        titleRow.setAlignment(Pos.BASELINE_LEFT);

        List<Node> parts = new ArrayList<>(List.of(lessonNumber, titleRow));

        if (!lesson.buildsOn().isEmpty()) {
            // Nothing is locked: these just point back to the earlier lessons this one uses.
            VBox buildsOn = new VBox(2);
            Label intro = new Label(Text.get("gr.buildsOn"));
            intro.getStyleClass().add("lesson-text");
            buildsOn.getChildren().add(intro);
            for (GrammarLesson.BuildsOn earlier : lesson.buildsOn()) {
                lessonEntry(earlier.lesson()).ifPresent(earlierEntry -> {
                    Hyperlink back = new Hyperlink(earlier.note() + " ↩");
                    back.getStyleClass().add("web-link");
                    back.setOnAction(event -> lessonList.getSelectionModel().select(earlierEntry));
                    buildsOn.getChildren().add(back);
                });
            }
            parts.add(buildsOn);
        }

        // The headings a reader scrolls past count as the lesson's reading steps.
        List<Node> readingSteps = new ArrayList<>();
        Node inThisLesson = heading(Text.get("gr.inThisLesson"));
        readingSteps.add(inThisLesson);
        parts.add(inThisLesson);
        VBox points = new VBox(4);
        points.getStyleClass().add("lesson-card");
        points.setPadding(new Insets(12, 18, 12, 18));
        for (String point : lesson.points()) {
            Label line = new Label("• " + point);
            line.setWrapText(true);
            line.getStyleClass().add("lesson-text");
            points.getChildren().add(line);
        }
        parts.add(points);

        for (GrammarLesson.Section section : lesson.sections()) {
            Node sectionHeading = heading(section.heading());
            readingSteps.add(sectionHeading);
            parts.add(sectionHeading);
            for (String paragraph : section.explanation()) {
                Label text = new Label(paragraph);
                text.setWrapText(true);
                text.getStyleClass().add(paragraph.startsWith("• ") ? "lesson-point" : "lesson-text");
                parts.add(text);
            }
            VBox examples = new VBox();
            examples.getStyleClass().add("lesson-card");
            for (GrammarLesson.Example example : section.examples()) {
                examples.getChildren().add(sentenceRow("", example.japanese(), example.reading(),
                        example.romaji(), example.english()));
            }
            parts.add(examples);
        }

        Node conversationHeading = heading(Text.get("gr.conversation", lesson.conversation().situation()));
        readingSteps.add(conversationHeading);
        parts.add(conversationHeading);
        VBox conversation = new VBox();
        conversation.getStyleClass().add("lesson-card");
        for (GrammarLesson.Line line : lesson.conversation().lines()) {
            conversation.getChildren().add(sentenceRow(line.speaker(), line.japanese(), line.reading(),
                    line.romaji(), line.english()));
        }
        parts.add(conversation);

        parts.add(heading(Text.get("gr.check")));
        VBox questions = new VBox(18);
        questions.getStyleClass().add("lesson-card");
        Label result = new Label();
        result.setWrapText(true);
        Button tryAgain = new Button(Text.get("gr.tryAgain"));
        tryAgain.setOnAction(event -> showLesson(entry));
        setShown(tryAgain, false);
        Checking checking = new Checking(lesson, result, tryAgain);
        for (GrammarLesson.Question question : lesson.questions()) {
            questions.getChildren().add(questionBox(question, checking::answered));
        }
        HBox resultRow = new HBox(12, result, tryAgain);
        resultRow.setAlignment(Pos.CENTER_LEFT);
        resultRow.setPadding(new Insets(0, 0, 6, 0));
        questions.getChildren().add(resultRow);
        parts.add(questions);

        parts.add(heading(Text.get("gr.yourTurn")));
        VBox writing = new VBox(18);
        writing.getStyleClass().add("lesson-card");
        writing.setPadding(new Insets(14, 18, 14, 18));
        for (GrammarLesson.WritingPrompt prompt : lesson.writing()) {
            writing.getChildren().add(writingBox(prompt));
        }
        parts.add(writing);

        immersion.forLesson(lesson.id()).ifPresent(suggestion -> {
            parts.add(heading(Text.get("gr.hearItForReal")));
            Label listenFor = new Label(suggestion.listenFor());
            listenFor.getStyleClass().add("lesson-text");
            listenFor.setWrapText(true);
            listenFor.setMinHeight(Region.USE_PREF_SIZE);
            HBox tile = ImmersionPane.tile(suggestion.material(), openInBrowser, true);
            // About as wide as one tile on the Immersion page, rather than stretched across the lesson.
            tile.setMaxWidth(560);
            parts.add(new VBox(10, listenFor, tile));
        });

        parts.add(heading(Text.get("gr.learnMore")));
        VBox links = new VBox(4);
        for (GrammarGuide.Link link : lesson.links()) {
            links.getChildren().add(webLink(link.title(), link.url()));
        }
        parts.add(links);

        int index = lessonList.getItems().indexOf(entry);
        if (index + 1 < lessonList.getItems().size()
                && lessonList.getItems().get(index + 1) instanceof LessonEntry next) {
            Button nextLesson = new Button(Text.get("gr.nextLesson", next.lesson().title()));
            nextLesson.setOnAction(event -> lessonList.getSelectionModel().select(next));
            parts.add(nextLesson);
        }

        lessonView.getChildren().setAll(parts);
        lessonScroll.setVvalue(0);
        lessonProgress.start(lesson, readingSteps, checking);
    }

    private Optional<LessonEntry> lessonEntry(String id) {
        return lessonList.getItems().stream()
                .filter(entry -> entry instanceof LessonEntry lessonEntry && lessonEntry.lesson().id().equals(id))
                .map(LessonEntry.class::cast)
                .findFirst();
    }

    private GrammarGuide.Level levelOf(GrammarLesson lesson) {
        return guide.levels().stream().filter(level -> level.lessons().contains(lesson)).findFirst()
                .orElse(guide.levels().getFirst());
    }

    /** A Japanese sentence with its reading, romaji, English, 🔊, and (in conversations) who says it. */
    private Node sentenceRow(String speakerName, String japanese, String reading, String romaji, String english) {
        Label sentence = new Label(japanese);
        sentence.getStyleClass().add("example-japanese");
        sentence.setWrapText(true);
        HBox top = new HBox(8);
        if (!speakerName.isEmpty()) {
            Label who = new Label(speakerName);
            who.getStyleClass().add("speaker");
            who.setMinWidth(Region.USE_PREF_SIZE);
            top.getChildren().add(who);
        }
        top.getChildren().addAll(sentence, ListenButton.of(speaker, () -> reading));
        top.setAlignment(Pos.CENTER_LEFT);
        Label kana = new Label(reading);
        kana.getStyleClass().add("example-reading");
        kana.setWrapText(true);
        Label latin = new Label(romaji);
        latin.getStyleClass().add("example-romaji");
        latin.setWrapText(true);
        Label meaning = new Label(english);
        meaning.setWrapText(true);
        VBox row = new VBox(2, top, kana, latin, meaning);
        row.getStyleClass().addAll("breakdown-row", "sentence-row");
        // Right-click a sentence to add its words to a deck, like on the Translate page.
        Label added = new Label();
        added.setWrapText(true);
        added.textProperty().addListener((observable, before, text) -> setShown(added, !text.isEmpty()));
        setShown(added, false);
        row.getChildren().add(added);
        ContextMenu menu = new ContextMenu();
        row.setOnContextMenuRequested(event -> {
            JapaneseDictionary loaded = dictionary.getNow(null);
            if (loaded == null) {
                MenuItem loading = new MenuItem(Text.get("dict.loading"));
                loading.setDisable(true);
                menu.getItems().setAll(loading);
            } else {
                List<DictionaryEntry> words = loaded.sentenceWords().wordsIn(japanese).stream()
                        .map(SentenceWords.Found::entry).toList();
                AddToDeckMenu.fillWithWords(menu, words, wordBank, added);
            }
            menu.show(row, event.getScreenX(), event.getScreenY());
            event.consume();
        });
        return row;
    }

    /**
     * The bar above a lesson showing how much of it is done: each part read (its heading scrolled
     * into view) and each check question answered is one step, and a finished lesson is full.
     */
    private final class LessonProgress {

        private final ProgressBar bar = new ProgressBar(0);
        private final Label count = new Label();
        private final HBox view = new HBox(12, bar, count);
        private GrammarLesson lesson;
        private List<Node> readingSteps = List.of();
        private Checking checking;
        private int stepsRead;

        LessonProgress() {
            bar.getStyleClass().add("deck-progress");
            bar.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(bar, Priority.ALWAYS);
            count.getStyleClass().add("progress");
            count.setMinWidth(Region.USE_PREF_SIZE);
            view.setAlignment(Pos.CENTER_LEFT);
            view.setPadding(new Insets(0, 16, 0, 4));
            setShown(view, false);
        }

        /** Begins tracking a newly shown lesson, or hides the bar when {@code shownLesson} is null. */
        void start(GrammarLesson shownLesson, List<Node> headings, Checking lessonChecking) {
            setShown(view, shownLesson != null);
            lesson = shownLesson;
            readingSteps = headings;
            checking = lessonChecking;
            stepsRead = 0;
            if (lesson != null) {
                updateReading();
                update();
            }
        }

        /** Hides the bar, for pages that aren't a lesson (practice, free resources). */
        void stop() {
            start(null, List.of(), null);
        }

        /** Counts the headings that have come into view; scrolling back up never un-reads them. */
        void updateReading() {
            if (lesson == null) {
                return;
            }
            double viewport = lessonScroll.getViewportBounds().getHeight();
            double hidden = Math.max(0, lessonView.getHeight() - viewport);
            double bottomInView = lessonScroll.getVvalue() * hidden + viewport;
            int inView = (int) readingSteps.stream()
                    .filter(heading -> heading.getBoundsInParent().getMinY() < bottomInView)
                    .count();
            if (inView > stepsRead) {
                stepsRead = inView;
                update();
            }
        }

        void update() {
            if (lesson == null) {
                return;
            }
            int total = readingSteps.size() + lesson.questions().size();
            int done = progress.isFinished(lesson) ? total : stepsRead + checking.answered;
            bar.setProgress((double) done / total);
            count.setText(Text.get("gr.lessonProgress", done, total));
        }
    }

    /** Keeps count of a lesson's answers, and finishes the lesson when all are right. */
    private final class Checking {

        private final GrammarLesson lesson;
        private final Label result;
        private final Button tryAgain;
        private int answered;
        private int right;

        Checking(GrammarLesson lesson, Label result, Button tryAgain) {
            this.lesson = lesson;
            this.result = result;
            this.tryAgain = tryAgain;
        }

        void answered(boolean wasRight) {
            answered++;
            right += wasRight ? 1 : 0;
            lessonProgress.update();
            int total = lesson.questions().size();
            if (answered < total) {
                return;
            }
            if (right == total) {
                boolean saved = progress.markFinished(lesson);
                result.setText(Text.get(saved ? "gr.allRight" : "gr.allRightNotSaved", total));
                result.getStyleClass().setAll("label", saved ? "success" : "error");
                lessonList.refresh();
            } else {
                result.setText(Text.get("gr.someRight", right, total));
                result.getStyleClass().setAll("label", "lesson-text");
                setShown(tryAgain, true);
            }
        }
    }

    /** A question with its choices; {@code onAnswered} hears whether the pick was right. */
    private Node questionBox(GrammarLesson.Question question, Consumer<Boolean> onAnswered) {
        Label prompt = new Label(question.prompt());
        prompt.getStyleClass().add("question-prompt");
        prompt.setWrapText(true);
        VBox box = new VBox(8, prompt, GrammarReadings.label(sentenceWords(), question.prompt()));
        if (!question.hint().isBlank()) {
            Label hint = new Label("\"" + question.hint() + "\"");
            hint.getStyleClass().add("lesson-text");
            box.getChildren().add(hint);
        }
        Label feedback = new Label();
        feedback.setWrapText(true);
        HBox choices = new HBox(10);
        List<Integer> order = question.shuffledOrder(random);
        List<Button> buttons = new ArrayList<>();
        for (int choice : order) {
            Button button = new Button();
            button.setGraphic(GrammarReadings.choice(sentenceWords(), question.choices().get(choice)));
            button.getStyleClass().add("grammar-choice");
            button.setWrapText(true);
            buttons.add(button);
            choices.getChildren().add(button);
        }
        Button rightButton = buttons.get(order.indexOf(question.answer()));
        for (Button button : buttons) {
            button.setOnAction(event -> {
                boolean right = button == rightButton;
                for (Button other : buttons) {
                    other.setDisable(true);
                }
                // A wrong pick also shows the right one, so a wrong answer still teaches.
                rightButton.getStyleClass().add("choice-right");
                if (!right) {
                    button.getStyleClass().add("choice-wrong");
                }
                feedback.setText(Text.get(right ? "quiz.right" : "quiz.notQuite") + " " + question.explanation());
                feedback.getStyleClass().setAll("label", right ? "success" : "lesson-text");
                onAnswered.accept(right);
            });
        }
        box.getChildren().addAll(choices, feedback);
        return box;
    }

    /** A writing prompt: a box to write in (with the あ switch), and an example answer to compare. */
    private Node writingBox(GrammarLesson.WritingPrompt prompt) {
        Label task = new Label(prompt.prompt());
        task.getStyleClass().add("lesson-text");
        task.setWrapText(true);
        TextArea answerBox = new TextArea();
        answerBox.setPromptText(Text.get("gr.writePrompt"));
        answerBox.setPrefRowCount(2);
        answerBox.setWrapText(true);
        answerBox.getStyleClass().add("translate-input");
        HBox.setHgrow(answerBox, Priority.ALWAYS);
        HBox writeRow = new HBox(8, answerBox, KanaInput.attach(answerBox));
        writeRow.setAlignment(Pos.TOP_LEFT);

        GrammarLesson.Example example = prompt.answer();
        Node exampleAnswer = sentenceRow("", example.japanese(), example.reading(), example.romaji(), example.english());
        setShown(exampleAnswer, false);
        Button show = new Button(Text.get("gr.showExample"));
        show.setOnAction(event -> {
            boolean showing = !exampleAnswer.isVisible();
            setShown(exampleAnswer, showing);
            show.setText(Text.get(showing ? "gr.hideExample" : "gr.showExample"));
        });
        return new VBox(8, task, writeRow, show, exampleAnswer);
    }

    // ---------- Practice: a mix of questions from several lessons ----------

    private void startPractice() {
        if (guide == null) {
            return;
        }
        List<GrammarLesson> lessons = guide.allLessons();
        List<GrammarPractice.Item> round = GrammarPractice.round(lessons, progress::isFinished,
                GrammarPractice.QUESTIONS_PER_ROUND, random);
        boolean fromFinished = GrammarPractice.fromFinishedLessons(lessons, progress::isFinished);
        // No lesson is open while practicing, so clicking any lesson afterwards opens it.
        lessonList.getSelectionModel().clearSelection();
        showPracticeQuestion(round, 0, new ArrayList<>(), fromFinished);
    }

    private void showPracticeQuestion(List<GrammarPractice.Item> round, int index, List<GrammarPractice.Item> missed,
            boolean fromFinished) {
        GrammarPractice.Item item = round.get(index);
        Label title = new Label(Text.get("gr.practice"));
        title.getStyleClass().add("section-title");
        Label where = new Label(Text.get("gr.practiceWhere", index + 1, round.size(), lessonName(item.lesson())));
        where.getStyleClass().add("progress");
        where.setWrapText(true);
        Label source = new Label(Text.get(fromFinished ? "gr.fromFinished" : "gr.fromAll"));
        source.getStyleClass().add("lesson-text");
        source.setWrapText(true);

        boolean last = index + 1 == round.size();
        Button next = new Button(Text.get(last ? "gr.seeResults" : "gr.nextQuestion"));
        next.getStyleClass().add("primary");
        setShown(next, false);
        next.setOnAction(event -> {
            if (last) {
                showPracticeResults(round, missed);
            } else {
                showPracticeQuestion(round, index + 1, missed, fromFinished);
            }
        });
        VBox card = new VBox(questionBox(item.question(), right -> {
            if (!right) {
                missed.add(item);
            }
            setShown(next, true);
            next.requestFocus();
        }));
        card.getStyleClass().add("lesson-card");
        card.setPadding(new Insets(0, 18, 14, 18));

        lessonView.getChildren().setAll(title, where, source, card, next);
        lessonScroll.setVvalue(0);
        lessonProgress.stop();
    }

    private void showPracticeResults(List<GrammarPractice.Item> round, List<GrammarPractice.Item> missed) {
        Label title = new Label(Text.get("gr.results"));
        title.getStyleClass().add("section-title");
        int right = round.size() - missed.size();
        Label score = new Label(Text.get("gr.score", right, round.size()));
        score.getStyleClass().add("stat-number");
        List<Node> parts = new ArrayList<>(List.of(title, score));
        if (missed.isEmpty()) {
            Label perfect = new Label(Text.get("gr.perfect"));
            perfect.getStyleClass().add("success");
            parts.add(perfect);
        } else {
            parts.add(heading(Text.get("gr.goOver")));
            VBox links = new VBox(4);
            for (GrammarLesson lesson : missed.stream().map(GrammarPractice.Item::lesson).distinct().toList()) {
                lessonEntry(lesson.id()).ifPresent(entry -> {
                    Hyperlink back = new Hyperlink(lessonName(lesson) + " ↩");
                    back.getStyleClass().add("web-link");
                    back.setOnAction(event -> lessonList.getSelectionModel().select(entry));
                    links.getChildren().add(back);
                });
            }
            parts.add(links);
        }
        Button again = new Button(Text.get("gr.again"));
        again.getStyleClass().add("primary");
        again.setOnAction(event -> startPractice());
        parts.add(again);
        lessonView.getChildren().setAll(parts);
        lessonScroll.setVvalue(0);
        lessonProgress.stop();
    }

    /** A lesson's level, number, and title, such as "N5 lesson 2: Particles 1". */
    private String lessonName(GrammarLesson lesson) {
        String level = levelOf(lesson).level();
        return lessonEntry(lesson.id())
                .map(entry -> Text.get("gr.lessonName", level, entry.number(), lesson.title()))
                .orElse(level + ": " + lesson.title());
    }

    // ---------- Free resources and the levels beyond N3 ----------

    private void showResources() {
        Label title = new Label(Text.get("gr.resources"));
        title.getStyleClass().add("section-title");
        Label intro = new Label(Text.get("gr.resourcesIntro"));
        intro.getStyleClass().add("lesson-text");
        intro.setWrapText(true);
        List<Node> parts = new ArrayList<>(List.of(title, intro));

        VBox resources = new VBox(12);
        resources.getStyleClass().add("lesson-card");
        resources.setPadding(new Insets(14, 18, 14, 18));
        for (GrammarGuide.Resource resource : guide.resources()) {
            Label description = new Label(resource.description());
            description.getStyleClass().add("lesson-text");
            description.setWrapText(true);
            resources.getChildren().add(new VBox(2, webLink(resource.title(), resource.url()), description));
        }
        parts.add(resources);

        parts.add(heading(Text.get("gr.beyond")));
        Label beyondIntro = new Label(Text.get("gr.beyondIntro"));
        beyondIntro.getStyleClass().add("lesson-text");
        beyondIntro.setWrapText(true);
        parts.add(beyondIntro);
        VBox beyond = new VBox(4);
        for (GrammarGuide.Link link : guide.beyond()) {
            beyond.getChildren().add(webLink(link.title(), link.url()));
        }
        parts.add(beyond);

        lessonView.getChildren().setAll(parts);
        lessonScroll.setVvalue(0);
        lessonProgress.stop();
    }

    /** A link that opens {@code url} in the web browser, if it's one of the guide's trusted sites. */
    private Hyperlink webLink(String title, String url) {
        Hyperlink link = new Hyperlink(title + " ↗");
        link.getStyleClass().add("web-link");
        link.setTooltip(new Tooltip(url));
        link.setOnAction(event -> {
            if (GrammarGuide.isTrustedLink(url)) {
                openInBrowser.accept(url);
            }
            link.setVisited(false);
        });
        return link;
    }

    private static Label heading(String text) {
        Label heading = new Label(text);
        heading.getStyleClass().add("card-heading");
        heading.setPadding(new Insets(8, 0, 0, 0));
        return heading;
    }

    /** One row in the list: a level heading with its progress, a lesson with ✓, or the resources page. */
    private class EntryCell extends ListCell<Entry> {

        private final Label number = new Label();
        private final Label title = new Label();
        private final Label done = new Label("✓");
        private final HBox lessonRow;
        private final Label levelTitle = new Label();
        private final Label levelProgress = new Label();
        private final VBox levelRow = new VBox(2, levelTitle, levelProgress);

        EntryCell() {
            number.getStyleClass().add("progress");
            number.setMinWidth(Region.USE_PREF_SIZE);
            title.setWrapText(true);
            done.getStyleClass().add("success");
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            lessonRow = new HBox(10, number, title, spacer, done);
            lessonRow.setAlignment(Pos.CENTER_LEFT);
            levelTitle.getStyleClass().add("level-title");
            levelProgress.getStyleClass().add("progress");
            // Wrap long titles to the list's width instead of scrolling sideways.
            setPrefWidth(0);
        }

        @Override
        protected void updateItem(Entry entry, boolean empty) {
            super.updateItem(entry, empty);
            setText(null);
            getStyleClass().remove("level-cell");
            switch (empty ? null : entry) {
                case LevelEntry(GrammarGuide.Level level) -> {
                    long finished = level.lessons().stream().filter(progress::isFinished).count();
                    levelTitle.setText(level.level() + " · " + level.title());
                    levelProgress.setText(Text.get("gr.levelProgress", finished, level.lessons().size()));
                    getStyleClass().add("level-cell");
                    setGraphic(levelRow);
                }
                case LessonEntry(GrammarLesson lesson, int lessonNumber) -> {
                    number.setText(String.valueOf(lessonNumber));
                    title.setText(lesson.title());
                    done.setVisible(progress.isFinished(lesson));
                    setGraphic(lessonRow);
                }
                case ResourcesEntry resources -> {
                    number.setText("↗");
                    title.setText(Text.get("gr.resourcesEntry"));
                    done.setVisible(false);
                    setGraphic(lessonRow);
                }
                case null -> setGraphic(null);
            }
        }
    }

    private static void setShown(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }
}
