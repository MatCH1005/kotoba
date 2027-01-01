package com.matt.flashcards;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ScaleTransition;
import javafx.animation.SequentialTransition;
import javafx.animation.Timeline;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Arc;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.text.TextAlignment;
import javafx.util.Duration;

/**
 * The "Stats" page: your progress as story cards, one highlight at a time ({@link StatsReport}),
 * flipping over to the next one with a click (or Space), and a choice of this week, this month, or
 * all time for the practice cards. As a card opens, its number counts up and its picture grows in;
 * its button does what the card suggests, such as quizzing your most-missed word.
 */
class StatsPane extends VBox {

    /** Each half of a flip: closing to a line, then opening on the next card. */
    private static final Duration FLIP_HALF = Duration.millis(180);
    /** How long a number takes to count up, and a picture to grow in. */
    private static final Duration GROW = Duration.millis(700);
    /** A number at the start of the big text, such as 412 in "412" or 79 in "79%", to count up. */
    private static final Pattern LEADING_NUMBER = Pattern.compile("^(\\d+)(.*)$");
    private static final double BAR_HEIGHT = 70;
    private static final double SPLIT_WIDTH = 360;
    private static final double RING_RADIUS = 34;
    private static final double RING_STROKE = 8;

    private final WordBank wordBank;
    private final AppSettings settings;
    private final GrammarProgress grammarProgress;
    private final GrammarGuide grammarGuide;
    private final Consumer<StatsReport.Action> onAction;
    private final Label caption = new Label();
    private final Label big = new Label();
    private final Label unit = new Label();
    private final StackPane picture = new StackPane();
    private final Label note = new Label();
    private final Button action = new Button();
    private final HBox dots = new HBox(8);
    private final VBox card = new VBox(10, caption, big, unit, picture, note, action);
    /** Whether the card is partway through flipping, so a quick second click doesn't skip a card. */
    private boolean flipping;
    /** The count-up and grow-in of the card showing, stopped if the card changes partway. */
    private Timeline growing;
    private StatsReport.Period period = StatsReport.Period.MONTH;
    private List<StatsReport.StatCard> cards = List.of();
    private int showing;

    /** @param onAction does what a card's button says: start a quiz, open a deck or a lesson */
    StatsPane(WordBank wordBank, AppSettings settings, GrammarProgress grammarProgress,
            Consumer<StatsReport.Action> onAction) {
        this.wordBank = wordBank;
        this.settings = settings;
        this.grammarProgress = grammarProgress;
        this.onAction = onAction;
        GrammarGuide guide;
        try {
            guide = GrammarGuide.load();
        } catch (IOException e) {
            // The grammar card just counts no lessons; the Grammar page explains the problem.
            guide = null;
        }
        grammarGuide = guide;

        ToggleGroup periods = new ToggleGroup();
        HBox periodRow = new HBox(10);
        periodRow.setAlignment(Pos.CENTER_LEFT);
        for (StatsReport.Period choice : StatsReport.Period.values()) {
            ToggleButton button = new ToggleButton();
            button.textProperty().bind(Text.bind("period." + choice.name().toLowerCase(Locale.ROOT)));
            button.getStyleClass().add("mode-choice");
            button.setToggleGroup(periods);
            button.setSelected(choice == period);
            button.setOnAction(event -> {
                button.setSelected(true);
                period = choice;
                rebuild(0);
            });
            periodRow.getChildren().add(button);
        }

        caption.getStyleClass().add("stats-caption");
        big.getStyleClass().add("stats-big");
        unit.getStyleClass().add("stats-unit");
        note.getStyleClass().add("stats-note");
        for (Label label : List.of(caption, big, unit, note)) {
            label.setWrapText(true);
            label.setTextAlignment(TextAlignment.CENTER);
            label.setMinHeight(Region.USE_PREF_SIZE);
        }
        action.getStyleClass().add("primary");
        VBox.setMargin(action, new Insets(8, 0, 0, 0));
        action.setOnAction(event -> onAction.accept(cards.get(showing).action()));
        card.getStyleClass().add("stats-card");
        card.setAlignment(Pos.CENTER);
        card.setCursor(Cursor.HAND);
        VBox.setVgrow(card, Priority.ALWAYS);
        // Click the card and it flips over to the next highlight; after the last, back to the first.
        // A click on its button does what the button says instead.
        card.setOnMouseClicked(event -> {
            if (!isInside(event.getTarget(), action)) {
                flipToNext();
            }
        });

        dots.setAlignment(Pos.CENTER_LEFT);
        Label hint = Text.label("stats.hint");
        hint.getStyleClass().add("stats-note");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox navigation = new HBox(12, dots, spacer, hint);
        navigation.setAlignment(Pos.CENTER_LEFT);

        setSpacing(16);
        setPadding(new Insets(20));
        getChildren().addAll(PageTitle.of(NavMenu.Page.STATS, "deck-title"), periodRow, card, navigation);

        // Space or → flips the card too, for the keyboard (Enter is left for the card's button).
        addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            KeyCode key = event.getCode();
            if (!event.isAltDown() && (key == KeyCode.SPACE || key == KeyCode.RIGHT)) {
                flipToNext();
                event.consume();
            }
        });
        // New quiz answers and words since last time, so the cards are made fresh each time the page opens.
        visibleProperty().addListener((observable, wasVisible, isVisible) -> {
            if (isVisible) {
                rebuild(0);
                requestFocus();
            }
        });
        rebuild(0);
        // The cards are written when they're made, so make them again in a new language, on the same card.
        Text.languageProperty().addListener((observable, oldLanguage, newLanguage) -> rebuild(showing));
    }

    /** Makes the cards again from the current practice, words, and lessons, and shows card {@code index}. */
    private void rebuild(int index) {
        List<Integer> finished = new ArrayList<>();
        int perLevel = 0;
        String nextLesson = null;
        if (grammarGuide != null) {
            for (GrammarGuide.Level level : grammarGuide.levels()) {
                finished.add((int) level.lessons().stream().filter(grammarProgress::isFinished).count());
                perLevel = Math.max(perLevel, level.lessons().size());
            }
            nextLesson = grammarGuide.allLessons().stream()
                    .filter(lesson -> !grammarProgress.isFinished(lesson))
                    .map(GrammarLesson::id)
                    .findFirst()
                    .orElse(null);
        }
        cards = StatsReport.cards(period, LocalDate.now(), wordBank.practiceLog(), wordBank.cards(), wordBank.decks(),
                settings.dailyGoal(), finished, perLevel, nextLesson);
        show(index);
    }

    /**
     * Flips the card over to the next highlight, like turning a flashcard: it narrows to a line,
     * the next highlight goes on, and it opens out again. After the last card, the first comes back.
     */
    private void flipToNext() {
        if (flipping) {
            return;
        }
        flipping = true;
        ScaleTransition close = new ScaleTransition(FLIP_HALF, card);
        close.setToX(0);
        close.setInterpolator(Interpolator.EASE_IN);
        ScaleTransition open = new ScaleTransition(FLIP_HALF, card);
        open.setToX(1);
        open.setInterpolator(Interpolator.EASE_OUT);
        close.setOnFinished(event -> show((showing + 1) % cards.size()));
        SequentialTransition flip = new SequentialTransition(close, open);
        flip.setOnFinished(event -> flipping = false);
        flip.play();
    }

    private void show(int index) {
        showing = Math.clamp(index, 0, cards.size() - 1);
        StatsReport.StatCard shown = cards.get(showing);
        caption.setText(shown.caption());
        unit.setText(shown.unit());
        setShown(unit, !shown.unit().isEmpty());
        note.setText(shown.note());
        setShown(action, shown.action() != null);
        if (shown.action() != null) {
            action.setText(shown.action().label());
        }
        dots.getChildren().clear();
        for (int i = 0; i < cards.size(); i++) {
            Region dot = new Region();
            dot.getStyleClass().addAll("stats-dot", i == showing ? "stats-dot-on" : "stats-dot-off");
            dots.getChildren().add(dot);
        }

        if (growing != null) {
            growing.stop();
        }
        growing = new Timeline();
        countUp(shown.big(), growing);
        picture.getChildren().clear();
        setShown(picture, shown.picture() != null);
        if (shown.picture() != null) {
            picture.getChildren().add(switch (shown.picture()) {
                case StatsReport.Bars bars -> bars(bars, growing);
                case StatsReport.Ring ring -> ring(ring, growing);
                case StatsReport.Split split -> split(split, growing);
            });
        }
        growing.play();
    }

    /** Shows {@code text} with its leading number (if it has one) counting up from 0. */
    private void countUp(String text, Timeline timeline) {
        Matcher number = LEADING_NUMBER.matcher(text);
        if (!number.matches() || Integer.parseInt(number.group(1)) == 0) {
            big.setText(text);
            return;
        }
        int target = Integer.parseInt(number.group(1));
        String rest = number.group(2);
        DoubleProperty counted = new SimpleDoubleProperty(0);
        counted.addListener((observable, before, now) -> big.setText(Math.round(now.doubleValue()) + rest));
        big.setText("0" + rest);
        timeline.getKeyFrames().add(new KeyFrame(GROW, new KeyValue(counted, target, Interpolator.EASE_OUT)));
    }

    /** Day bars rising from the bottom, with the day picked out (the best day) in the accent color. */
    private static Node bars(StatsReport.Bars bars, Timeline timeline) {
        int tallest = Math.max(1, bars.values().stream().mapToInt(Integer::intValue).max().orElse(1));
        double width = bars.values().size() <= 7 ? 26 : Math.max(4, 300.0 / bars.values().size());
        HBox row = new HBox(bars.values().size() <= 7 ? 10 : 3);
        row.setAlignment(Pos.BOTTOM_CENTER);
        for (int i = 0; i < bars.values().size(); i++) {
            Region bar = new Region();
            bar.getStyleClass().addAll("stats-bar", i == bars.highlight() ? "stats-bar-on" : "stats-bar-off");
            bar.setPrefWidth(width);
            bar.setMinWidth(width);
            // Even a day with nothing shows as a sliver, so the week reads as seven days.
            double height = Math.max(3, BAR_HEIGHT * bars.values().get(i) / tallest);
            bar.setMinHeight(0);
            bar.setPrefHeight(0);
            bar.setMaxHeight(Region.USE_PREF_SIZE);
            timeline.getKeyFrames().add(new KeyFrame(GROW,
                    new KeyValue(bar.prefHeightProperty(), height, Interpolator.EASE_OUT)));
            VBox column = new VBox(4, bar);
            column.setAlignment(Pos.BOTTOM_CENTER);
            column.setMinHeight(BAR_HEIGHT);
            if (i < bars.labels().size()) {
                Label day = new Label(bars.labels().get(i));
                day.getStyleClass().add("stats-note");
                column.getChildren().add(day);
            }
            row.getChildren().add(column);
        }
        return row;
    }

    /** A ring that fills clockwise from the top to the fraction. */
    private static Node ring(StatsReport.Ring ring, Timeline timeline) {
        // Both arcs share one center on a fixed-size canvas. (In a StackPane each was centered by its
        // own size, so a part-filled arc drifted to the middle instead of starting at the top.)
        double center = RING_RADIUS + RING_STROKE;
        Arc track = new Arc(center, center, RING_RADIUS, RING_RADIUS, 0, 360);
        track.getStyleClass().add("stats-ring-track");
        Arc fill = new Arc(center, center, RING_RADIUS, RING_RADIUS, 90, 0);
        fill.getStyleClass().add("stats-ring-fill");
        for (Arc arc : List.of(track, fill)) {
            arc.setStrokeWidth(RING_STROKE);
            arc.setStrokeLineCap(StrokeLineCap.ROUND);
            arc.setFill(null);
        }
        // A negative length goes clockwise, starting from 90° (the top).
        timeline.getKeyFrames().add(new KeyFrame(GROW,
                new KeyValue(fill.lengthProperty(), -360 * Math.clamp(ring.fraction(), 0, 1), Interpolator.EASE_OUT)));
        Pane canvas = new Pane(track, fill);
        double size = 2 * center;
        canvas.setMinSize(size, size);
        canvas.setPrefSize(size, size);
        canvas.setMaxSize(size, size);
        return canvas;
    }

    /** One bar split into mastered, learning, struggling, and new words, each part growing to its share. */
    private static Node split(StatsReport.Split split, Timeline timeline) {
        int[] counts = {split.mastered(), split.learning(), split.struggling(), split.newWords()};
        String[] styles = {"stats-split-mastered", "stats-split-learning", "stats-split-struggling", "stats-split-new"};
        int total = Math.max(1, split.mastered() + split.learning() + split.struggling() + split.newWords());
        HBox bar = new HBox();
        bar.getStyleClass().add("stats-split");
        bar.setMaxWidth(Region.USE_PREF_SIZE);
        for (int i = 0; i < counts.length; i++) {
            if (counts[i] == 0) {
                continue;
            }
            Region part = new Region();
            part.getStyleClass().add(styles[i]);
            part.setPrefHeight(14);
            part.setMinWidth(0);
            part.setPrefWidth(0);
            // Any part with words gets at least a sliver, so a few mastered words still show.
            double width = Math.max(4, SPLIT_WIDTH * counts[i] / total);
            timeline.getKeyFrames().add(new KeyFrame(GROW,
                    new KeyValue(part.prefWidthProperty(), width, Interpolator.EASE_OUT)));
            bar.getChildren().add(part);
        }
        return bar;
    }

    private static boolean isInside(Object target, Node container) {
        for (Node node = target instanceof Node n ? n : null; node != null; node = node.getParent()) {
            if (node == container) {
                return true;
            }
        }
        return false;
    }

    private static void setShown(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }
}
