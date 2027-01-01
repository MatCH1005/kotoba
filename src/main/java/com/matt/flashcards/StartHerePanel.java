package com.matt.flashcards;

import java.util.Set;
import java.util.function.BooleanSupplier;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

/**
 * One slim line at the top of Home for a beginner: "Next step · 2 of 5 done: Flip through them as
 * flashcards [Open Review] ✕", the first {@link StartHere} step not done yet, with a button that
 * does it. It goes away once every step is done, or when the user hides it with ✕.
 */
class StartHerePanel extends HBox {

    private final AppSettings settings;
    private final WordBank wordBank;
    private final BooleanSupplier firstLessonFinished;
    private final StepActions actions;
    private final Label progress = new Label();
    private final Label step = new Label();
    private final Button doStep = new Button();
    private StartHere.Step next;

    /** What each step's button does. */
    interface StepActions {
        void open(StartHere.Step step);
    }

    StartHerePanel(AppSettings settings, WordBank wordBank, BooleanSupplier firstLessonFinished,
            StepActions actions, Runnable onHidden) {
        this.settings = settings;
        this.wordBank = wordBank;
        this.firstLessonFinished = firstLessonFinished;
        this.actions = actions;

        progress.getStyleClass().add("start-here-progress");
        progress.setMinWidth(Region.USE_PREF_SIZE);
        step.setMinWidth(0);
        doStep.getStyleClass().add("primary");
        doStep.setMinWidth(Region.USE_PREF_SIZE);
        doStep.setOnAction(event -> {
            if (next != null) {
                actions.open(next);
            }
        });
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Button hide = new Button("✕");
        hide.getStyleClass().add("menu-button-icon");
        hide.setTooltip(Text.tooltip("startHere.hide"));
        hide.setOnAction(event -> {
            settings.setFlag(StartHere.HIDDEN, true);
            onHidden.run();
        });

        getStyleClass().add("start-here");
        setSpacing(12);
        setAlignment(Pos.CENTER_LEFT);
        getChildren().addAll(progress, step, doStep, spacer, hide);
        refresh();
    }

    /** Whether the line is left off Home: hidden by the user, or every step is done. */
    boolean isHidden() {
        return settings.flag(StartHere.HIDDEN) || next == null;
    }

    /** Shows the first step not done yet, after what the user has done so far. */
    void refresh() {
        Set<StartHere.Step> done = StartHere.done(settings, wordBank, firstLessonFinished.getAsBoolean());
        next = null;
        for (StartHere.Step candidate : StartHere.Step.values()) {
            if (!done.contains(candidate)) {
                next = candidate;
                break;
            }
        }
        if (next == null) {
            return;
        }
        progress.setText(Text.get("startHere.progress", done.size(), StartHere.Step.values().length));
        step.setText(next.description());
        doStep.setText(next.action());
    }
}
