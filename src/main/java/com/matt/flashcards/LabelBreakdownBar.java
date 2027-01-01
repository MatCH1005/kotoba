package com.matt.flashcards;

import java.util.List;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;

/**
 * A bar split into colored parts, one per label (Mastered green, Learning blue, Struggling red,
 * New gray), each as wide as its share of the deck's words.
 */
class LabelBreakdownBar extends GridPane {

    private static final List<MasteryLabel> ORDER = List.of(
            MasteryLabel.MASTERED, MasteryLabel.LEARNING, MasteryLabel.STRUGGLING, MasteryLabel.NEW);

    private static final double HEIGHT = 12;

    LabelBreakdownBar() {
        getStyleClass().add("breakdown-bar");
        setMinHeight(HEIGHT);
        setPrefHeight(HEIGHT);
        setMaxHeight(HEIGHT);
        setMaxWidth(Double.MAX_VALUE);
        // Round the ends of the whole bar, including the colored parts at each end.
        Rectangle roundedEnds = new Rectangle();
        roundedEnds.setArcWidth(HEIGHT);
        roundedEnds.setArcHeight(HEIGHT);
        roundedEnds.widthProperty().bind(widthProperty());
        roundedEnds.heightProperty().bind(heightProperty());
        setClip(roundedEnds);
    }

    void show(DeckProgress progress) {
        getChildren().clear();
        getColumnConstraints().clear();
        if (progress.total() == 0) {
            return;
        }
        int column = 0;
        for (MasteryLabel label : ORDER) {
            int count = progress.count(label);
            if (count == 0) {
                continue;
            }
            ColumnConstraints width = new ColumnConstraints();
            width.setPercentWidth(100.0 * count / progress.total());
            getColumnConstraints().add(width);
            Region part = new Region();
            part.getStyleClass().addAll("breakdown-part", "breakdown-" + label.name().toLowerCase());
            part.setMaxWidth(Double.MAX_VALUE);
            part.setMinHeight(HEIGHT);
            add(part, column++, 0);
        }
    }
}
