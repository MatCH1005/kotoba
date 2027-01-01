package com.matt.flashcards;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntPredicate;
import javafx.beans.binding.Bindings;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * The "Settings" page: the language of the app's text and the color theme, which both change the
 * whole app at once, how many words each deck has to work on, and the daily goal. All are
 * remembered next time.
 */
class SettingsPane extends VBox {

    /**
     * @param settings where the choices are remembered
     * @param applyTheme switches the open window to a theme
     */
    SettingsPane(AppSettings settings, Consumer<Theme> applyTheme) {
        VBox content = new VBox(16, PageTitle.of(NavMenu.Page.SETTINGS, "deck-title"), languagePanel(settings),
                appearancePanel(settings, applyTheme), wordsToWorkOnPanel(settings), dailyGoalPanel(settings));
        content.setMaxWidth(720);
        // A little room before the scroll bar, so it never touches the panels.
        content.setPadding(new Insets(0, 8, 0, 0));
        // More panels than fit a short window, so the page scrolls instead of cutting off its title.
        ScrollPane scroller = new ScrollPane(content);
        scroller.setFitToWidth(true);
        scroller.getStyleClass().add("plain-scroll");
        VBox.setVgrow(scroller, Priority.ALWAYS);
        setPadding(new Insets(20, 6, 20, 20));
        getChildren().add(scroller);
    }

    /** English or 繁體中文, each named in its own language; the whole app switches at once. */
    private static VBox languagePanel(AppSettings settings) {
        Label saveProblem = saveProblem("settings.language.saveProblem");
        ToggleGroup languages = new ToggleGroup();
        FlowPane row = new FlowPane(12, 12);
        for (Language language : Language.values()) {
            ToggleButton button = new ToggleButton(language.ownName());
            button.setToggleGroup(languages);
            button.getStyleClass().add("mode-choice");
            button.setSelected(language == settings.language());
            button.setOnAction(event -> {
                // One is always chosen: clicking the chosen one again keeps it.
                button.setSelected(true);
                Text.setLanguage(language);
                showIf(saveProblem, !settings.setLanguage(language));
            });
            row.getChildren().add(button);
        }
        return panel("settings.language", "settings.language.hint", row, saveProblem);
    }

    /** The color themes, each with a swatch of its colors. */
    private static VBox appearancePanel(AppSettings settings, Consumer<Theme> applyTheme) {
        Label saveProblem = saveProblem("settings.appearance.saveProblem");
        ToggleGroup themes = new ToggleGroup();
        FlowPane row = new FlowPane(12, 12);
        for (Theme theme : Theme.values()) {
            ToggleButton button = new ToggleButton();
            button.textProperty().bind(Text.bind(theme.nameKey()));
            button.setGraphic(swatch(theme));
            button.setToggleGroup(themes);
            button.getStyleClass().add("mode-choice");
            button.setSelected(theme == settings.theme());
            button.setOnAction(event -> {
                button.setSelected(true);
                applyTheme.accept(theme);
                showIf(saveProblem, !settings.setTheme(theme));
            });
            row.getChildren().add(button);
        }
        return panel("settings.appearance", "settings.appearance.hint", row, saveProblem);
    }

    /** Two small dots with a theme's page and accent colors, so each choice shows what it looks like. */
    private static HBox swatch(Theme theme) {
        HBox swatch = new HBox(3, dot(theme.pageColor()), dot(theme.accentColor()));
        swatch.setAlignment(Pos.CENTER);
        return swatch;
    }

    private static Region dot(String color) {
        Region dot = new Region();
        dot.getStyleClass().add("theme-dot");
        // The theme's own color, whatever theme is showing now.
        dot.setStyle("-fx-background-color: " + color + ";");
        return dot;
    }

    /** How many words each deck has to work on, with − and + to change it. */
    private static VBox wordsToWorkOnPanel(AppSettings settings) {
        return numberPanel("settings.wordsToWorkOn", settings.wordsToWorkOnProperty(), StudyBatch.STEP,
                StudyBatch.SMALLEST, StudyBatch.LARGEST, settings::setWordsToWorkOn);
    }

    /** How many quiz questions to answer each day, shown on Home, with − and + to change it. */
    private static VBox dailyGoalPanel(AppSettings settings) {
        return numberPanel("settings.dailyGoal", settings.dailyGoalProperty(), DailyGoal.STEP, DailyGoal.SMALLEST,
                DailyGoal.LARGEST, settings::setDailyGoal);
    }

    /**
     * A settings panel for one number: a title, a hint, and the number with − and + buttons that
     * change it by {@code step} between {@code smallest} and {@code largest}.
     *
     * @param key where the panel's text is in {@link Text}: the title, then {@code key.hint} and
     *     {@code key.count}, how the number is shown, such as "%d words"
     * @param save sets and saves a new number, returning false if it couldn't be saved
     */
    private static VBox numberPanel(String key, ReadOnlyIntegerProperty number, int step, int smallest, int largest,
            IntPredicate save) {
        Label count = new Label();
        count.getStyleClass().add("settings-count");
        count.textProperty().bind(Bindings.createStringBinding(() -> Text.get(key + ".count", number.get()),
                number, Text.languageProperty()));
        Button fewer = new Button("−" + step);
        Button more = new Button("+" + step);
        Label saveProblem = saveProblem("settings.saveProblem");
        Runnable updateButtons = () -> {
            fewer.setDisable(number.get() <= smallest);
            more.setDisable(number.get() >= largest);
        };
        for (Button button : List.of(fewer, more)) {
            int change = button == fewer ? -step : step;
            button.setOnAction(event -> {
                showIf(saveProblem, !save.test(number.get() + change));
                updateButtons.run();
            });
        }
        updateButtons.run();
        HBox countRow = new HBox(12, fewer, count, more);
        countRow.setAlignment(Pos.CENTER_LEFT);
        return panel(key, key + ".hint", countRow, saveProblem);
    }

    /** One panel: a title and a hint (from {@link Text}), the choice itself, and its save problem. */
    private static VBox panel(String titleKey, String hintKey, Region choice, Label saveProblem) {
        Label title = new Label();
        title.textProperty().bind(Text.bind(titleKey));
        title.getStyleClass().add("section-title");
        Label hint = new Label();
        hint.textProperty().bind(Text.bind(hintKey));
        hint.getStyleClass().add("lesson-text");
        hint.setWrapText(true);
        VBox panel = new VBox(10, title, hint, choice, saveProblem);
        panel.getStyleClass().add("settings-panel");
        return panel;
    }

    /** A hidden error line saying a choice couldn't be saved. */
    private static Label saveProblem(String key) {
        Label saveProblem = new Label();
        saveProblem.textProperty().bind(Text.bind(key));
        saveProblem.getStyleClass().add("error");
        saveProblem.setWrapText(true);
        showIf(saveProblem, false);
        return saveProblem;
    }

    private static void showIf(Label label, boolean shown) {
        label.setVisible(shown);
        label.setManaged(shown);
    }
}
