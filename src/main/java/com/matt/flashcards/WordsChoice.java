package com.matt.flashcards;

import java.util.List;
import java.util.function.Predicate;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * The choice, on Quiz and Review, between all of a deck's words and only the words to work on
 * ({@link StudyBatch}), with a note saying what those are. How many words that is comes from the
 * Settings page. Quiz also offers the words the user mixes up ({@link MixUp}), listing the pairs,
 * and the words that have a sound-alike or look-alike ({@link DistractorPicker#hasTrueAlike}).
 */
class WordsChoice extends VBox {

    private static final double NOTE_WIDTH = 560;
    /** How many mix-up pairs are listed before "and N more", few enough that Start quiz stays in view. */
    private static final int PAIRS_SHOWN = 4;

    private final RadioButton allWords = new RadioButton();
    private final RadioButton workOn = new RadioButton();
    private final RadioButton mixUps = new RadioButton();
    private final RadioButton alikes = new RadioButton();
    /** Which words have a true sound-alike or look-alike; null until the dictionary has loaded. */
    private Predicate<Card> hasAlike;
    private final Label note = new Label();
    private final Label pairs = new Label();
    /** The mix-ups listed last, so they can be listed again in a new language. */
    private List<Card> listedCards = List.of();
    private Deck listedDeck = DecksPane.ALL_WORDS;
    private final ReadOnlyIntegerProperty size;
    private Runnable onChanged = () -> { };

    /**
     * @param quizChoices whether to offer "Words you mix up" and "Sound-alikes and look-alikes" too
     *     (on Quiz, not Review)
     */
    WordsChoice(ReadOnlyIntegerProperty wordsToWorkOn, boolean quizChoices) {
        size = wordsToWorkOn;
        ToggleGroup group = new ToggleGroup();
        allWords.setToggleGroup(group);
        workOn.setToggleGroup(group);
        mixUps.setToggleGroup(group);
        alikes.setToggleGroup(group);
        allWords.setSelected(true);
        allWords.textProperty().bind(Text.bind("words.all"));
        mixUps.textProperty().bind(Text.bind("words.mixUps"));
        alikes.textProperty().bind(Text.bind("words.alikes"));
        group.selectedToggleProperty().addListener((observable, oldChoice, newChoice) -> {
            showNote();
            showPairs(isMixUps());
            onChanged.run();
        });
        Text.languageProperty().addListener((observable, oldLanguage, newLanguage) -> {
            updateText();
            showNote();
            listMixUps(listedCards, listedDeck);
        });
        showNote();
        size.addListener((observable, oldSize, newSize) -> {
            updateText();
            onChanged.run();
        });
        updateText();

        note.setWrapText(true);
        // Narrow enough to wrap beside the Quiz page's labels, and always tall enough for every line.
        note.setMaxWidth(NOTE_WIDTH);
        note.setMinHeight(Region.USE_PREF_SIZE);
        pairs.getStyleClass().add("lesson-text");
        pairs.setWrapText(true);
        pairs.setMaxWidth(NOTE_WIDTH);
        pairs.setMinHeight(Region.USE_PREF_SIZE);
        showPairs(false);
        // The choices wrap onto a second line rather than squeezing the page.
        FlowPane choices = new FlowPane(20, 6, allWords, workOn);
        if (quizChoices) {
            choices.getChildren().addAll(mixUps, alikes);
        }
        choices.setAlignment(Pos.CENTER_LEFT);
        setSpacing(6);
        getChildren().addAll(choices, note, pairs);
    }

    /** Runs {@code action} whenever the choice, or the number of words to work on, changes. */
    void setOnChanged(Runnable action) {
        onChanged = action;
    }

    boolean isWorkOn() {
        return workOn.isSelected();
    }

    /** Chooses "Words you mix up", as when a quiz on them is started from another page. */
    void chooseMixUps() {
        mixUps.setSelected(true);
    }

    boolean isMixUps() {
        return mixUps.isSelected();
    }

    boolean isAlikes() {
        return alikes.isSelected();
    }

    /** Whether the dictionary has loaded, so the sound-alikes and look-alikes can be found. */
    boolean canFindAlikes() {
        return hasAlike != null;
    }

    /** Tells the choice which words have a true sound-alike or look-alike, once the dictionary has loaded. */
    void setAlikeTest(Predicate<Card> test) {
        hasAlike = test;
        onChanged.run();
    }

    /**
     * The words to use from {@code cards}: all of {@code deck}, only its words to work on, the
     * ones mixed up, or the ones with a sound-alike or look-alike.
     */
    Predicate<Card> words(List<Card> cards, Deck deck) {
        if (isMixUps()) {
            return DecksPane.wordsIn(deck).and(card -> !card.mixUps().isEmpty());
        }
        if (isAlikes()) {
            return hasAlike == null ? card -> false : DecksPane.wordsIn(deck).and(hasAlike);
        }
        return isWorkOn() ? StudyBatch.nextWords(cards, deck, size.get()) : DecksPane.wordsIn(deck);
    }

    /**
     * Lists the mix-ups among {@code cards} in {@code deck} under the choice, such as
     * "今日 (today) ↔ 今年 (this year)", when "Words you mix up" is chosen.
     */
    void listMixUps(List<Card> cards, Deck deck) {
        listedCards = cards;
        listedDeck = deck;
        List<String> lines = cards.stream()
                .filter(DecksPane.wordsIn(deck))
                .flatMap(card -> card.mixUps().stream().map(mixUp -> pair(card, mixUp)))
                .toList();
        String shown = String.join("\n", lines.subList(0, Math.min(PAIRS_SHOWN, lines.size())));
        pairs.setText(lines.size() > PAIRS_SHOWN
                ? shown + "\n" + Text.get("words.morePairs", lines.size() - PAIRS_SHOWN) : shown);
        showPairs(isMixUps() && !lines.isEmpty());
    }

    private static String pair(Card card, MixUp mixUp) {
        return card.word() + " (" + card.meaning() + ")  ↔  " + mixUp.with().word() + " (" + mixUp.with().meaning()
                + ")";
    }

    private void showPairs(boolean shown) {
        pairs.setVisible(shown);
        pairs.setManaged(shown);
    }

    private void updateText() {
        workOn.setText(Text.get("words.workOn", size.get()));
    }

    /** Says what the chosen words are. */
    private void showNote() {
        note.setText(isMixUps() ? Text.get("words.mixUps.note", MixUp.CLEARED_AFTER)
                : isAlikes() ? Text.get("words.alikes.note") : Text.get("words.workOn.note"));
    }
}
