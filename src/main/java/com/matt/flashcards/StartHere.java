package com.matt.flashcards;

import java.util.EnumSet;
import java.util.Set;

/**
 * The first steps for someone completely new to Japanese, in order, and which of them they have
 * done. Shown at the top of Home so a beginner knows where to start among all the pages.
 */
final class StartHere {

    /** Remembered in settings when the Kana page is opened. */
    static final String KANA_OPENED = "startHereKanaOpened";
    /** Remembered in settings when a Review card's answer is shown. */
    static final String CARD_REVIEWED = "startHereCardReviewed";
    /** Remembered in settings when the user hides the steps. */
    static final String HIDDEN = "startHereHidden";
    /** The starter deck step 2 adds. */
    static final String FIRST_DECK = "Beginner essentials";

    enum Step {
        KANA("startHere.kana"),
        FIRST_WORDS("startHere.firstWords"),
        FLASHCARDS("startHere.flashcards"),
        QUIZ("startHere.quiz"),
        GRAMMAR("startHere.grammar");

        /** Where the step's words are in {@link Text}; its button's words are under {@code key.action}. */
        private final String key;

        Step(String key) {
            this.key = key;
        }

        String description() {
            return Text.get(key);
        }

        /** What the step's button says before the step is done. */
        String action() {
            return Text.get(key + ".action");
        }
    }

    private StartHere() {
    }

    /**
     * Which steps are done: Kana opened, the Beginner essentials deck added, a Review card turned
     * over, a word quizzed, and grammar Lesson 1 finished.
     */
    static Set<Step> done(AppSettings settings, WordBank wordBank, boolean firstLessonFinished) {
        Set<Step> done = EnumSet.noneOf(Step.class);
        if (settings.flag(KANA_OPENED)) {
            done.add(Step.KANA);
        }
        if (wordBank.deckNamed(FIRST_DECK).isPresent()) {
            done.add(Step.FIRST_WORDS);
        }
        if (settings.flag(CARD_REVIEWED)) {
            done.add(Step.FLASHCARDS);
        }
        // Only quizzes change a word's label, so any word that isn't New has been quizzed.
        if (wordBank.cards().stream().anyMatch(card -> card.label() != MasteryLabel.NEW)) {
            done.add(Step.QUIZ);
        }
        if (firstLessonFinished) {
            done.add(Step.GRAMMAR);
        }
        return done;
    }

    /** Remembers that something happened once, without rewriting the settings file every time. */
    static void remember(AppSettings settings, String key) {
        if (!settings.flag(key)) {
            settings.setFlag(key, true);
        }
    }
}
