package com.matt.flashcards;

import java.util.List;
import java.util.function.Consumer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * The "Info" page: what the app is for, a line about each page with a button to open it, and a
 * few tips. It opens by itself the first time the app runs, so a new user knows where to start;
 * after that it's in the ☰ menu.
 */
class WelcomePane extends VBox {

    /** The pages listed, in order; each one's line is the {@link Text} "info." + its name. */
    private static final List<NavMenu.Page> PAGES = List.of(NavMenu.Page.DICTIONARY, NavMenu.Page.TRANSLATE,
            NavMenu.Page.GRAMMAR, NavMenu.Page.KANA, NavMenu.Page.DECKS, NavMenu.Page.REVIEW, NavMenu.Page.QUIZ,
            NavMenu.Page.IMMERSION, NavMenu.Page.STATS, NavMenu.Page.SETTINGS);

    private static final List<String> TIPS = List.of("info.tip.romaji", "info.tip.rightClick", "info.tip.listen");

    private final Consumer<NavMenu.Page> goTo;
    private final Runnable showStartHere;

    /**
     * @param goTo opens a page
     * @param showStartHere brings back Home's Start here steps (if hidden) and opens Home
     */
    WelcomePane(Consumer<NavMenu.Page> goTo, Runnable showStartHere) {
        this.goTo = goTo;
        this.showStartHere = showStartHere;
        setPadding(new Insets(20));
        // The page is all text, so a new language rebuilds it.
        Text.languageProperty().addListener((observable, oldLanguage, newLanguage) -> build());
        build();
    }

    private void build() {
        Label welcome = new Label(Text.get("info.welcome"));
        welcome.getStyleClass().add("deck-title");
        welcome.setWrapText(true);
        Label purpose = new Label(Text.get("info.purpose"));
        purpose.getStyleClass().add("lesson-text");
        purpose.setWrapText(true);

        VBox pages = new VBox();
        pages.getStyleClass().add("lesson-card");
        for (NavMenu.Page page : PAGES) {
            HBox name = PageTitle.of(page, "section-title");
            name.setMinWidth(220);
            Label description = new Label(Text.get("info." + page.nameKey().substring("page.".length())));
            description.getStyleClass().add("lesson-text");
            description.setWrapText(true);
            description.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(description, Priority.ALWAYS);
            Button open = new Button(Text.get("info.open"));
            open.setMinWidth(Region.USE_PREF_SIZE);
            open.setOnAction(event -> goTo.accept(page));
            HBox row = new HBox(16, name, description, open);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("breakdown-row");
            pages.getChildren().add(row);
        }

        Label tipsTitle = new Label(Text.get("info.tips"));
        tipsTitle.getStyleClass().add("card-heading");
        VBox tips = new VBox(6);
        for (String tip : TIPS) {
            Label line = new Label("• " + Text.get(tip));
            line.getStyleClass().add("lesson-text");
            line.setWrapText(true);
            tips.getChildren().add(line);
        }

        Button home = new Button(Text.get("info.goHome"));
        home.getStyleClass().add("primary");
        home.setOnAction(event -> goTo.accept(NavMenu.Page.HOME));
        Button startHere = new Button(Text.get("info.showSteps"));
        startHere.setOnAction(event -> showStartHere.run());
        HBox buttons = new HBox(12, home, startHere);

        VBox content = new VBox(16, PageTitle.of(NavMenu.Page.INFO, "deck-title"), welcome, purpose, pages,
                tipsTitle, tips, buttons);
        content.setPadding(new Insets(0, 16, 20, 0));
        content.setMaxWidth(980);
        ScrollPane scroller = new ScrollPane(content);
        scroller.setFitToWidth(true);
        scroller.getStyleClass().add("plain-scroll");
        VBox.setVgrow(scroller, Priority.ALWAYS);
        getChildren().setAll(scroller);
    }
}
