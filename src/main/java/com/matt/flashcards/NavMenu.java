package com.matt.flashcards;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import javafx.animation.FadeTransition;
import javafx.animation.TranslateTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * The ☰ menu: a panel that slides in over the page with the app's pages, and slides away again
 * once one is picked (or when the user clicks outside it or presses Escape). It stays out of
 * sight the rest of the time, so the pages get the whole window.
 */
class NavMenu extends StackPane {

    /** The app's pages, in the order the menu lists them. */
    enum Page {
        HOME("ホーム"),
        DICTIONARY("辞書"),
        TRANSLATE("翻訳"),
        GRAMMAR("文法"),
        KANA("かな"),
        DECKS("単語帳"),
        REVIEW("復習"),
        QUIZ("クイズ"),
        IMMERSION("没入"),
        STATS("統計"),
        SETTINGS("設定"),
        INFO("案内");

        private final String japaneseName;

        Page(String japaneseName) {
            this.japaneseName = japaneseName;
        }

        /** The key of the page's name in {@link Text}, such as "page.home". */
        String nameKey() {
            return "page." + name().toLowerCase(Locale.ROOT);
        }

        /** The page's name in the chosen language. */
        String displayName() {
            return Text.get(nameKey());
        }

        /** The page's name in Japanese, which stays the same in every language. */
        String japaneseName() {
            return japaneseName;
        }

        /** A few words in the chosen language saying what the page is for, as on Home's tiles. */
        String purpose() {
            return Text.get(nameKey() + ".purpose");
        }
    }

    private static final double PANEL_WIDTH = 240;
    private static final Duration SLIDE_TIME = Duration.millis(180);

    private final Region scrim = new Region();
    private final VBox panel = new VBox(4);
    private final ToggleGroup pageGroup = new ToggleGroup();
    private final Map<Page, ToggleButton> pageButtons = new EnumMap<>(Page.class);

    /** @param onPage called with the page the user picked */
    NavMenu(Consumer<Page> onPage) {
        scrim.getStyleClass().add("menu-scrim");
        scrim.setOnMouseClicked(event -> close());

        Label title = new Label();
        title.textProperty().bind(Text.bind("app.name"));
        title.getStyleClass().add("menu-title");
        panel.getChildren().add(title);
        for (Page page : Page.values()) {
            ToggleButton button = new ToggleButton();
            button.setGraphic(PageTitle.of(page, "nav-english"));
            // Screen readers use the name in the chosen language.
            button.accessibleTextProperty().bind(Text.bind(page.nameKey()));
            button.getStyleClass().add("nav-item");
            button.setMaxWidth(Double.MAX_VALUE);
            button.setToggleGroup(pageGroup);
            button.setOnAction(event -> {
                // Keep the current page chosen if it is clicked again.
                button.setSelected(true);
                onPage.accept(page);
                close();
            });
            pageButtons.put(page, button);
            if (page == Page.SETTINGS) {
                // Settings and Info are about the app, not study pages, so they sit apart at the bottom.
                Region divider = new Region();
                divider.getStyleClass().add("menu-divider");
                VBox.setMargin(divider, new Insets(8, 4, 8, 4));
                panel.getChildren().add(divider);
            }
            panel.getChildren().add(button);
            if (page == Page.HOME) {
                // Home stands out from the pages, with a divider line below it.
                button.getStyleClass().add("home-item");
                Region divider = new Region();
                divider.getStyleClass().add("menu-divider");
                VBox.setMargin(divider, new Insets(8, 4, 8, 4));
                panel.getChildren().add(divider);
            }
        }
        panel.getStyleClass().add("nav-menu");
        panel.setMaxWidth(PANEL_WIDTH);
        panel.setPrefWidth(PANEL_WIDTH);
        StackPane.setAlignment(panel, Pos.TOP_LEFT);
        panel.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                close();
            }
        });

        getChildren().addAll(scrim, panel);
        setVisible(false);
    }

    /** Marks {@code page} as the one showing, without opening the menu. */
    void markPage(Page page) {
        pageButtons.get(page).setSelected(true);
    }

    boolean isOpen() {
        return isVisible();
    }

    void open() {
        setVisible(true);
        panel.setTranslateX(-PANEL_WIDTH);
        TranslateTransition slide = new TranslateTransition(SLIDE_TIME, panel);
        slide.setToX(0);
        FadeTransition fade = new FadeTransition(SLIDE_TIME, scrim);
        fade.setFromValue(0);
        fade.setToValue(1);
        slide.play();
        fade.play();
        ToggleButton current = (ToggleButton) pageGroup.getSelectedToggle();
        (current != null ? current : pageButtons.get(Page.DICTIONARY)).requestFocus();
    }

    void close() {
        if (!isVisible()) {
            return;
        }
        TranslateTransition slide = new TranslateTransition(SLIDE_TIME, panel);
        slide.setToX(-PANEL_WIDTH);
        FadeTransition fade = new FadeTransition(SLIDE_TIME, scrim);
        fade.setToValue(0);
        slide.setOnFinished(event -> setVisible(false));
        slide.play();
        fade.play();
    }
}
