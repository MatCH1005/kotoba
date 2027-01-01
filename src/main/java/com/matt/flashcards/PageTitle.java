package com.matt.flashcards;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;

/**
 * A page or menu title in the chosen language with its Japanese name beside it in smaller text.
 * It changes as soon as the language does.
 */
final class PageTitle {

    private PageTitle() {
    }

    /** {@code styleClass} styles the translated part, such as "deck-title" for a page heading. */
    static HBox of(NavMenu.Page page, String styleClass) {
        Label translated = new Label();
        translated.textProperty().bind(Text.bind(page.nameKey()));
        translated.getStyleClass().addAll(styleClass, "title-english");
        Label japanese = new Label(page.japaneseName());
        japanese.getStyleClass().add("title-japanese");
        HBox title = new HBox(10, translated, japanese);
        title.setAlignment(Pos.BASELINE_LEFT);
        return title;
    }
}
