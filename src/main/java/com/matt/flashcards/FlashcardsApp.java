package com.matt.flashcards;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import javafx.application.Application;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.image.Image;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

/** The app's window: a slim top bar whose ☰ menu switches between the app's pages. */
public class FlashcardsApp extends Application {

    private final StackPane pages = new StackPane();
    private final PageHistory<NavMenu.Page> history = new PageHistory<>();
    private final Button backButton = new Button("←");
    private NavMenu menu;
    private HomePane homePane;
    private DictionaryPane dictionaryPane;
    private TranslatePane translatePane;
    private GrammarPane grammarPane;
    private ReviewPane reviewPane;
    private QuizPane quizPane;
    private WelcomePane welcomePane;
    private KanaPane kanaPane;
    private ImmersionPane immersionPane;
    private StatsPane statsPane;
    private DecksPane decksPane;
    private AppSettings settings;
    private SettingsPane settingsPane;
    private SearchBar searchBar;
    private Scene scene;

    @Override
    public void start(Stage stage) {
        settings = AppSettings.inHomeFolder();
        // Before anything is shown, even an error loading the words, so it is all in the chosen language.
        Text.setLanguage(settings.language());
        WordBank wordBank = new WordBank(CardStore.inHomeFolder());
        wordBank.load();
        // The dictionary takes a second or two to load, so load it in the background while the
        // window opens; the Dictionary and Quiz pages use it once it is ready.
        CompletableFuture<JapaneseDictionary> dictionary = CompletableFuture.supplyAsync(() -> {
            try {
                return JapaneseDictionary.load();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });

        // One Japanese voice for the whole app, so a new 🔊 click stops the word still being read.
        JapaneseSpeaker speaker = new JapaneseSpeaker();
        // The A / あ / ア switches suggest kanji from the dictionary once it has loaded.
        KanaInput.useDictionary(dictionary);
        dictionaryPane = new DictionaryPane(wordBank, dictionary, speaker);
        translatePane = new TranslatePane(ApiKeyStore.inHomeFolder(), TranslationHistory.inHomeFolder(),
                speaker, wordBank, settings, dictionary);
        // The Grammar and Quiz pages share one record of finished lessons, so both always agree.
        GrammarProgress grammarProgress = GrammarProgress.inHomeFolder();
        grammarPane = new GrammarPane(grammarProgress, speaker, getHostServices()::showDocument,
                wordBank, dictionary);
        reviewPane = new ReviewPane(wordBank, speaker, settings);
        quizPane = new QuizPane(wordBank, dictionary, speaker, grammarProgress, settings, lesson -> {
            showPage(NavMenu.Page.GRAMMAR);
            grammarPane.openLesson(lesson.id());
        });
        decksPane = new DecksPane(wordBank, speaker, settings);
        homePane = new HomePane(wordBank, this::showPage, this::openDeck, settings,
                grammarPane::isFirstLessonFinished, step -> doStartHereStep(step, wordBank),
                getHostServices()::showDocument);
        // Only one page is visible at a time; the ☰ menu (or Home's buttons) choose which.
        welcomePane = new WelcomePane(this::showPage, () -> {
            settings.setFlag(StartHere.HIDDEN, false);
            showPage(NavMenu.Page.HOME);
        });
        kanaPane = new KanaPane(speaker);
        immersionPane = new ImmersionPane(getHostServices()::showDocument);
        statsPane = new StatsPane(wordBank, settings, grammarProgress, this::doStatsAction);
        settingsPane = new SettingsPane(settings, this::applyTheme);
        pages.getChildren().setAll(homePane, dictionaryPane, translatePane, grammarPane, reviewPane, quizPane, decksPane,
                welcomePane, kanaPane, immersionPane, statsPane, settingsPane);
        menu = new NavMenu(this::showPage);
        // The very first time, open on the welcome so a new user knows where to start.
        if (settings.isFirstRun()) {
            settings.markWelcomeSeen();
            showPage(NavMenu.Page.INFO);
        } else {
            showPage(NavMenu.Page.HOME);
        }

        Button menuButton = new Button("☰");
        menuButton.getStyleClass().add("menu-button-icon");
        menuButton.setOnAction(event -> menu.open());
        menuButton.setTooltip(Text.tooltip("topBar.menu"));
        backButton.getStyleClass().add("menu-button-icon");
        backButton.setOnAction(event -> goBack());
        backButton.setTooltip(Text.tooltip("topBar.back"));
        Button homeButton = new Button("⌂");
        homeButton.getStyleClass().add("menu-button-icon");
        homeButton.setOnAction(event -> showPage(NavMenu.Page.HOME));
        homeButton.setTooltip(Text.tooltip("topBar.home"));
        // A search for pages and decks, beside ⌂ like a music app's; the window's title names the app.
        searchBar = new SearchBar(wordBank, this::openSearchResult);
        HBox topBar = new HBox(6, menuButton, backButton, homeButton, searchBar);
        topBar.getStyleClass().add("top-bar");
        topBar.setAlignment(Pos.CENTER_LEFT);

        BorderPane window = new BorderPane(pages);
        window.setTop(topBar);
        // Always exactly the window's size: when a page wanted more height than the window had, the
        // whole layout was centered and its top cut off, hiding the space above the search bar.
        window.setMinSize(0, 0);
        // The same for the pages: otherwise the tallest page (even a hidden one, such as Quiz's
        // setup) made every page taller than the window, centered, with its top cut off.
        pages.setMinSize(0, 0);
        scene = new Scene(new StackPane(window, menu), 1000, 700);
        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE && menu.isOpen()) {
                menu.close();
                event.consume();
            }
            // Alt+← goes back a page, like in a web browser or File Explorer.
            if (event.isAltDown() && event.getCode() == KeyCode.LEFT) {
                goBack();
                event.consume();
            }
            // Ctrl+F jumps to the open page's search box, wherever the user last clicked.
            if (event.isShortcutDown() && event.getCode() == KeyCode.F) {
                for (Node page : pages.getChildren()) {
                    if (page.isVisible() && page instanceof Searchable searchable) {
                        searchable.focusSearch();
                        event.consume();
                    }
                }
            }
        });
        // The back button on a mouse goes back a page too.
        scene.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            if (event.getButton() == MouseButton.BACK) {
                goBack();
                event.consume();
            }
        });
        scene.getStylesheets().add(
                Objects.requireNonNull(getClass().getResource("app.css")).toExternalForm());
        applyTheme(settings.theme());
        stage.titleProperty().bind(Text.bind("app.name"));
        stage.getIcons().add(new Image(
                Objects.requireNonNull(getClass().getResource("app-icon.png")).toExternalForm()));
        stage.setMinWidth(800);
        stage.setMinHeight(480);
        stage.setScene(scene);
        stage.show();
    }

    /** Switches the whole window to {@code theme} by swapping in its style sheet's colors. */
    private void applyTheme(Theme theme) {
        for (Theme other : Theme.values()) {
            if (other.styleSheet() != null) {
                scene.getStylesheets().remove(styleSheetUrl(other));
            }
        }
        if (theme.styleSheet() != null) {
            scene.getStylesheets().add(styleSheetUrl(theme));
        }
    }

    private String styleSheetUrl(Theme theme) {
        return Objects.requireNonNull(getClass().getResource(theme.styleSheet())).toExternalForm();
    }

    /** Opens something found with the top bar's search. */
    private void openSearchResult(AppSearch.Result result) {
        switch (result.kind()) {
            case PAGE -> showPage((NavMenu.Page) result.target());
            case DECK -> openDeck((Deck) result.target());
        }
    }

    private void openDeck(Deck deck) {
        showPage(NavMenu.Page.DECKS);
        decksPane.openDeck(deck);
    }

    /** Does one of Home's Start here steps: opens its page, adding the first deck if needed. */
    private void doStartHereStep(StartHere.Step step, WordBank wordBank) {
        switch (step) {
            case KANA -> showPage(NavMenu.Page.KANA);
            case FIRST_WORDS -> {
                Optional<Deck> deck = wordBank.deckNamed(StartHere.FIRST_DECK);
                if (deck.isPresent()) {
                    openDeck(deck.get());
                    return;
                }
                try {
                    StarterDeck starter = StarterDeck.loadAll().stream()
                            .filter(candidate -> candidate.name().equals(StartHere.FIRST_DECK))
                            .findFirst()
                            .orElseThrow(() -> new IOException("It is missing from the app."));
                    WordBank.DeckAddResult result = wordBank.addStarterDeck(starter);
                    if (result.saved()) {
                        openDeck(result.deck());
                    }
                } catch (IOException e) {
                    showError("Couldn't add the " + StartHere.FIRST_DECK + " deck", e.getMessage());
                }
            }
            case FLASHCARDS -> showPage(NavMenu.Page.REVIEW);
            case QUIZ -> showPage(NavMenu.Page.QUIZ);
            case GRAMMAR -> {
                showPage(NavMenu.Page.GRAMMAR);
                grammarPane.openFirstLesson();
            }
        }
    }

    /** Does what a Stats card's button says: start a quiz, or open Decks, a deck, or a lesson. */
    private void doStatsAction(StatsReport.Action action) {
        switch (action.kind()) {
            case QUIZ -> showPage(NavMenu.Page.QUIZ);
            case DECKS -> showPage(NavMenu.Page.DECKS);
            case DECK -> openDeck(action.deck());
            case QUIZ_WORD -> {
                showPage(NavMenu.Page.QUIZ);
                quizPane.quizOnWord(action.card());
            }
            case QUIZ_MIX_UPS -> {
                showPage(NavMenu.Page.QUIZ);
                quizPane.quizMixUps();
            }
            case LESSON -> {
                showPage(NavMenu.Page.GRAMMAR);
                grammarPane.openLesson(action.lessonId());
            }
        }
    }

    /** Goes to {@code page}, remembering the current one for the ← Back button. */
    private void showPage(NavMenu.Page page) {
        history.visit(page);
        display(page);
    }

    /** Returns to the page the user was on before, if there is one. */
    private void goBack() {
        if (menu.isOpen()) {
            menu.close();
        }
        history.back().ifPresent(this::display);
    }

    /** Shows {@code page} and marks it as the current page in the ☰ menu. */
    private void display(NavMenu.Page page) {
        // ← only appears when there is a page to go back to, instead of showing grayed out.
        backButton.setVisible(history.canGoBack());
        backButton.setManaged(history.canGoBack());
        Node shown = switch (page) {
            case HOME -> homePane;
            case DICTIONARY -> dictionaryPane;
            case TRANSLATE -> translatePane;
            case GRAMMAR -> grammarPane;
            case KANA -> {
                StartHere.remember(settings, StartHere.KANA_OPENED);
                yield kanaPane;
            }
            case DECKS -> decksPane;
            case REVIEW -> reviewPane;
            case QUIZ -> quizPane;
            case SETTINGS -> settingsPane;
            case IMMERSION -> immersionPane;
            case STATS -> statsPane;
            case INFO -> welcomePane;
        };
        for (Node child : pages.getChildren()) {
            child.setVisible(child == shown);
        }
        menu.markPage(page);
        // The search bar is created after the first page is shown.
        if (searchBar != null) {
            searchBar.clear();
        }
        switch (page) {
            case REVIEW -> reviewPane.onShown();
            case QUIZ -> quizPane.onShown();
            // Opening the Dictionary is almost always to look something up.
            case DICTIONARY -> dictionaryPane.focusSearch();
            case TRANSLATE -> translatePane.focusSearch();
            default -> { }
        }
    }

    static void showError(String header, String details) {
        Alert alert = new Alert(Alert.AlertType.ERROR, details);
        alert.setTitle(Text.get("app.name"));
        alert.setHeaderText(header);
        alert.showAndWait();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
