package com.matt.flashcards;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import javafx.collections.ListChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * The Home page the app opens on: a summary of how the user's words are doing, buttons to start
 * studying, each deck's progress (click one to open it), and the words that most need practice.
 */
class HomePane extends VBox {

    private static final int PRACTICE_WORDS_SHOWN = 3;
    /** Home's quick tiles: two rows of four (the essential pages and the last deck). */
    private static final int QUICK_TILE_COLUMNS = 4;

    private final WordBank wordBank;
    private final Consumer<NavMenu.Page> goTo;
    private final Consumer<Deck> openDeck;
    private final VBox body = new VBox(20);
    private final StartHerePanel startHere;
    private final AppSettings settings;
    private final Consumer<String> openInBrowser;
    /** The Immersion page's materials, for "Immersion for you"; empty if they couldn't be loaded. */
    private final List<ImmersionGuide.Material> immersion;
    /** How many times ↻ Other picks was clicked since the app opened. */
    private int pickRound;
    /** "Good evening" or the like, in place of a page title, as on a music app's home. */
    private final Label greeting = new Label();
    /** Today's daily goal ({@link DailyGoal}), a quiet line with a thin bar under the greeting. */
    private final Label goalText = new Label();
    private final ProgressBar goalBar = new ProgressBar();

    /**
     * @param goTo opens a page, as if picked from the ☰ menu
     * @param openDeck opens a deck on the Decks page
     * @param firstLessonFinished whether grammar Lesson 1 is finished, for the Start here steps
     * @param doStep does a Start here step, such as opening Lesson 1
     * @param openInBrowser opens a web address, for the immersion picks
     */
    HomePane(WordBank wordBank, Consumer<NavMenu.Page> goTo, Consumer<Deck> openDeck, AppSettings settings,
            BooleanSupplier firstLessonFinished, StartHerePanel.StepActions doStep, Consumer<String> openInBrowser) {
        this.wordBank = wordBank;
        this.goTo = goTo;
        this.openDeck = openDeck;
        this.settings = settings;
        this.openInBrowser = openInBrowser;
        List<ImmersionGuide.Material> loaded;
        try {
            loaded = ImmersionGuide.load();
        } catch (IOException e) {
            // The Immersion page explains the problem; Home just leaves the picks out.
            loaded = List.of();
        }
        immersion = loaded;
        startHere = new StartHerePanel(settings, wordBank, firstLessonFinished, doStep, this::refresh);

        setSpacing(20);
        // Less on the right, where the thin scroll bar sits, so the cards end as far from the window's
        // right edge as they start from its left.
        setPadding(new Insets(20, 6, 20, 20));
        // Home grows with the number of decks, so it scrolls when it doesn't fit the window.
        // A little room before the scroll bar, so it never touches the cards.
        body.setPadding(new Insets(0, 8, 0, 0));
        ScrollPane scroller = new ScrollPane(body);
        scroller.setFitToWidth(true);
        scroller.getStyleClass().add("plain-scroll");
        VBox.setVgrow(scroller, Priority.ALWAYS);
        greeting.getStyleClass().add("deck-title");
        goalText.getStyleClass().add("home-stats");
        goalBar.getStyleClass().add("deck-progress");
        goalBar.setPrefWidth(160);
        // A quiet way to the Stats page, beside the day's progress rather than as another tile.
        Hyperlink stats = new Hyperlink();
        stats.textProperty().bind(Text.bind("home.statsLink"));
        stats.getStyleClass().addAll("web-link", "section-link");
        stats.setOnAction(event -> goTo.accept(NavMenu.Page.STATS));
        HBox goal = new HBox(12, goalText, goalBar, stats);
        goal.setAlignment(Pos.CENTER_LEFT);
        settings.dailyGoalProperty().addListener((observable, oldGoal, newGoal) -> showDailyGoal());
        getChildren().addAll(new VBox(6, greeting, goal), scroller);

        wordBank.cards().addListener((ListChangeListener<Card>) change -> refresh());
        wordBank.decks().addListener((ListChangeListener<Deck>) change -> refresh());
        // Quiz answers change deck progress and the words that need practice, so refresh whenever
        // Home is shown again.
        visibleProperty().addListener((observable, wasVisible, isVisible) -> {
            if (isVisible) {
                refresh();
            }
        });
        // A new language shows at once: the whole page is rebuilt in it.
        Text.languageProperty().addListener((observable, oldLanguage, newLanguage) -> refresh());
        refresh();
    }

    /** Rebuilds the page from the current words and decks. */
    void refresh() {
        List<Card> cards = wordBank.cards();
        greeting.setText(RecentlyUsed.greeting(LocalTime.now()));
        showDailyGoal();
        startHere.refresh();
        if (cards.isEmpty()) {
            body.getChildren().setAll(quickTiles(), emptyState());
            showStartHereFirst();
            return;
        }
        DeckProgress progress = DeckProgress.of(cards);
        // The counts are one quiet line of text.
        Label counts = new Label(Text.get("home.counts", Text.count("count.words", progress.total()),
                progress.percentLearned(), progress.strugglingCount()));
        counts.getStyleClass().add("home-stats");

        HBox columns = new HBox(32, halfWidth(decksColumn()), halfWidth(practiceColumn()));
        body.getChildren().setAll(quickTiles(), counts, columns);
        if (!immersion.isEmpty()) {
            body.getChildren().add(immersionForYou(cards));
        }
        showStartHereFirst();
    }

    /**
     * A flat tile for each essential page, plus the deck opened last, four to a row, so each is
     * one click away.
     */
    private GridPane quickTiles() {
        GridPane tiles = new GridPane();
        tiles.setHgap(12);
        tiles.setVgap(12);
        for (int column = 0; column < QUICK_TILE_COLUMNS; column++) {
            ColumnConstraints share = new ColumnConstraints();
            share.setPercentWidth(100.0 / QUICK_TILE_COLUMNS);
            tiles.getColumnConstraints().add(share);
        }
        List<RecentlyUsed.Item> items = RecentlyUsed.tiles(settings, wordBank.decks());
        for (int i = 0; i < items.size(); i++) {
            tiles.add(quickTile(items.get(i)), i % QUICK_TILE_COLUMNS, i / QUICK_TILE_COLUMNS);
        }
        return tiles;
    }

    /** One tile: a square with the Japanese name, then the name and a line about it. */
    private Button quickTile(RecentlyUsed.Item item) {
        String name;
        String japanese;
        String about;
        if (item.isDeck()) {
            Deck deck = item.deck();
            List<Card> inDeck = wordBank.cards().stream().filter(card -> card.isIn(deck)).toList();
            name = deck.name();
            japanese = "単";
            about = Text.get("home.deckAbout", Text.count("count.words", inDeck.size()),
                    DeckProgress.of(inDeck).percentLearned());
        } else {
            name = item.page().displayName();
            japanese = item.page().japaneseName();
            about = item.page().purpose();
        }
        Label square = new Label(japanese);
        square.getStyleClass().add("quick-tile-square");
        Label title = new Label(name);
        title.getStyleClass().add("quick-tile-name");
        Label line = new Label(about);
        line.getStyleClass().add("page-button-purpose");
        HBox content = new HBox(12, square, new VBox(2, title, line));
        content.setAlignment(Pos.CENTER_LEFT);

        Button tile = new Button();
        tile.setGraphic(content);
        tile.getStyleClass().add("quick-tile");
        tile.setAccessibleText(name + ": " + about);
        tile.setMaxWidth(Double.MAX_VALUE);
        tile.setAlignment(Pos.CENTER_LEFT);
        tile.setOnAction(event -> {
            if (item.isDeck()) {
                openDeck.accept(item.deck());
            } else {
                goTo.accept(item.page());
            }
        });
        return tile;
    }

    /**
     * "Immersion for you", like a music app's "Made for you": one thing to read, one to listen to,
     * one to watch, and one song, at the user's level, changing each day or on ↻ Other picks, with a
     * link to the whole list.
     */
    private VBox immersionForYou(List<Card> cards) {
        long mastered = cards.stream().filter(card -> card.label() == MasteryLabel.MASTERED).count();
        ImmersionGuide.Level level = ImmersionGuide.levelFor(mastered);
        Label title = new Label(Text.get("home.immersion"));
        title.getStyleClass().add("section-title");
        Label forLevel = new Label(level + " · " + level.meaning());
        forLevel.getStyleClass().add("page-button-purpose");
        // A link right beside the title, so it clearly belongs to this section and not the one above.
        Hyperlink seeAll = new Hyperlink(Text.get("home.immersion.seeAll"));
        seeAll.getStyleClass().addAll("web-link", "section-link");
        seeAll.setOnAction(event -> goTo.accept(NavMenu.Page.IMMERSION));
        GridPane tiles = new GridPane();
        tiles.setHgap(12);
        showPicks(tiles, level);
        Hyperlink otherPicks = new Hyperlink(Text.get("home.immersion.otherPicks"));
        otherPicks.getStyleClass().addAll("web-link", "section-link");
        otherPicks.setTooltip(new Tooltip(Text.get("home.immersion.otherPicks.tip")));
        otherPicks.setOnAction(event -> {
            pickRound++;
            showPicks(tiles, level);
        });
        // ↻ Other picks sits at the right edge, above the tiles it changes.
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox header = new HBox(12, title, forLevel, seeAll, gap, otherPicks);
        // Ends where the text inside the tiles ends, not at their outer edge, so it doesn't stick out.
        HBox.setMargin(otherPicks, new Insets(0, 10, 0, 0));
        header.setAlignment(Pos.BASELINE_LEFT);

        VBox section = new VBox(10, header, tiles);
        // Extra space above, so the section reads as its own block below the two lists.
        VBox.setMargin(section, new Insets(12, 0, 0, 0));
        return section;
    }

    /**
     * Fills {@code tiles} with today's picks at {@code level}; each ↻ Other picks moves on to the
     * next set, as if it were a day later, until the app is reopened.
     */
    private void showPicks(GridPane tiles, ImmersionGuide.Level level) {
        List<ImmersionGuide.Material> picks =
                ImmersionGuide.picksFor(immersion, level, LocalDate.now().plusDays(pickRound));
        tiles.getChildren().clear();
        tiles.getColumnConstraints().clear();
        for (int i = 0; i < picks.size(); i++) {
            ColumnConstraints share = new ColumnConstraints();
            share.setPercentWidth(100.0 / picks.size());
            tiles.getColumnConstraints().add(share);
            HBox tile = ImmersionPane.tile(picks.get(i), openInBrowser, false);
            tile.setMaxHeight(Double.MAX_VALUE);
            tiles.add(tile, i, 0);
        }
    }

    /** Shows how many quiz questions were answered today out of the goal; once met, a quiet ✓. */
    private void showDailyGoal() {
        int answered = wordBank.answeredToday();
        int goal = settings.dailyGoal();
        goalText.setText(DailyGoal.progressText(answered, goal));
        goalBar.setProgress(DailyGoal.fraction(answered, goal));
        boolean met = DailyGoal.isMet(answered, goal);
        // Done is said by the text in the theme's color; the full bar would only repeat it.
        goalBar.setVisible(!met);
        goalBar.setManaged(!met);
        goalText.getStyleClass().remove("goal-done");
        if (met) {
            goalText.getStyleClass().add("goal-done");
        }
    }

    /** Puts the Start here steps at the top of the page, unless the user hid them. */
    private void showStartHereFirst() {
        if (!startHere.isHidden()) {
            body.getChildren().addFirst(startHere);
        }
    }

    /**
     * Makes a column share its row equally with the other: both start from no preferred width, so
     * the row's room is split in half however long their contents are.
     */
    private static VBox halfWidth(VBox column) {
        column.setPrefWidth(0);
        column.setMinWidth(0);
        return column;
    }

    /** What Home says before there are any words; the tiles above lead to Decks and the Dictionary. */
    private Label emptyState() {
        Label message = new Label(Text.get("home.empty"));
        message.setWrapText(true);
        return message;
    }

    /** "Your decks": All words and each deck, with its bar and %; click one to open it. */
    private VBox decksColumn() {
        Label title = new Label(Text.get("home.decks"));
        title.getStyleClass().add("section-title");
        VBox column = new VBox(6, title, deckRow(DecksPane.ALL_WORDS));
        for (Deck deck : wordBank.decks()) {
            column.getChildren().add(deckRow(deck));
        }
        HBox.setHgrow(column, Priority.ALWAYS);
        column.setMaxWidth(Double.MAX_VALUE);
        return column;
    }

    private HBox deckRow(Deck deck) {
        DeckProgress progress = DeckProgress.of(
                wordBank.cards().stream().filter(DecksPane.wordsIn(deck)).toList());
        Label name = new Label(deck.name() + " (" + progress.total() + ")");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        ProgressBar bar = new ProgressBar(progress.fractionLearned());
        bar.getStyleClass().add("deck-progress");
        bar.setPrefWidth(140);
        Label percent = new Label(progress.percentLearned() + "%");
        percent.getStyleClass().add("deck-percent");
        percent.setMinWidth(44);
        percent.setAlignment(Pos.CENTER_RIGHT);
        HBox row = new HBox(12, name, spacer, bar, percent);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("home-row");
        row.setOnMouseClicked(event -> openDeck.accept(deck));
        return row;
    }

    /** "Needs practice": the weakest words with their labels. */
    private VBox practiceColumn() {
        Label title = new Label(Text.get("home.practice"));
        title.getStyleClass().add("section-title");
        VBox column = new VBox(6, title);
        List<Card> weakest = PracticeSuggestions.weakest(wordBank.cards(), PRACTICE_WORDS_SHOWN);
        if (weakest.isEmpty()) {
            Label nothingToPractice = new Label(Text.get("home.practice.none"));
            nothingToPractice.setWrapText(true);
            column.getChildren().add(nothingToPractice);
        }
        for (Card card : weakest) {
            Label word = new Label(card.summary());
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            MasteryLabel mastery = card.label();
            Label tag = new Label(mastery.displayName());
            tag.getStyleClass().addAll("mastery-label", "mastery-" + mastery.name().toLowerCase());
            HBox row = new HBox(12, word, spacer, tag);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("home-row");
            column.getChildren().add(row);
        }
        // The rest are summed up in one row instead of listed, so Home fits without scrolling.
        int more = PracticeSuggestions.count(wordBank.cards()) - weakest.size();
        if (more > 0) {
            Label moreWords = new Label(Text.count("home.practice.more", more));
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            Label quizLink = new Label(Text.get("home.practice.quiz"));
            quizLink.getStyleClass().add("progress");
            HBox row = new HBox(12, moreWords, spacer, quizLink);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("home-row");
            row.setOnMouseClicked(event -> goTo.accept(NavMenu.Page.QUIZ));
            column.getChildren().add(row);
        }
        HBox.setHgrow(column, Priority.ALWAYS);
        column.setMaxWidth(Double.MAX_VALUE);
        return column;
    }
}
