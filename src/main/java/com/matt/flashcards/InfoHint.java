package com.matt.flashcards;

import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.util.Duration;

/** A small "ⓘ" that shows a tip when the mouse rests on it, instead of a line of tip text. */
final class InfoHint {

    private InfoHint() {
    }

    static Label of(String tip) {
        Label icon = new Label("ⓘ");
        icon.getStyleClass().add("info-hint");
        Tooltip tooltip = new Tooltip(tip);
        tooltip.setWrapText(true);
        tooltip.setMaxWidth(380);
        tooltip.setShowDelay(Duration.millis(150));
        tooltip.setShowDuration(Duration.seconds(30));
        icon.setTooltip(tooltip);
        return icon;
    }

    /** An ⓘ whose tip is the {@link Text} for {@code key}, changing with the language. */
    static Label forKey(String key) {
        Label icon = of("");
        icon.getTooltip().textProperty().bind(Text.bind(key));
        return icon;
    }
}
