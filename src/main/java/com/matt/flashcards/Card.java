package com.matt.flashcards;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * One flashcard: a Japanese word, its kana reading, its English meaning, an optional example
 * sentence, the user's review progress, the ids of the decks it is in, and the ids of the decks in
 * which the user picked it as a word to work on ({@link StudyBatch}; "all-words" for All words).
 * Reading and example may be empty; word and meaning may not.
 */
public record Card(
        String word,
        String reading,
        String meaning,
        String example,
        Progress progress,
        List<String> deckIds,
        List<String> pickedIn) {

    public Card {
        word = clean(word);
        // A kana word needs no reading; imported files sometimes repeat the word there anyway.
        reading = clean(reading).equals(word) ? "" : clean(reading);
        meaning = clean(meaning);
        example = clean(example);
        // Cards saved before progress tracking or decks existed have neither in the file.
        progress = progress == null ? Progress.NONE : progress;
        deckIds = deckIds == null ? List.of() : List.copyOf(new LinkedHashSet<>(deckIds));
        // Cards saved before words could be picked have none.
        pickedIn = pickedIn == null ? List.of() : List.copyOf(new LinkedHashSet<>(pickedIn));
        if (word.isEmpty()) {
            throw new IllegalArgumentException(Text.get("card.needWord"));
        }
        if (meaning.isEmpty()) {
            throw new IllegalArgumentException(Text.get("card.needMeaning"));
        }
    }

    /** A new card that has not been reviewed yet and is not in any deck. */
    public Card(String word, String reading, String meaning, String example) {
        this(word, reading, meaning, example, Progress.NONE, List.of());
    }

    /** A card with this progress and these decks that hasn't been picked to work on anywhere. */
    public Card(String word, String reading, String meaning, String example, Progress progress, List<String> deckIds) {
        this(word, reading, meaning, example, progress, deckIds, List.of());
    }

    public boolean isIn(Deck deck) {
        return deckIds.contains(deck.id());
    }

    /** Whether the user picked this card as a word to work on in {@code deck}. */
    public boolean isPickedIn(Deck deck) {
        return pickedIn.contains(deck.id());
    }

    /** This card picked as a word to work on in {@code deck} (if {@code picked}), or no longer picked there. */
    public Card withPicked(Deck deck, boolean picked) {
        List<String> newPickedIn = new ArrayList<>(pickedIn);
        newPickedIn.remove(deck.id());
        if (picked) {
            newPickedIn.add(deck.id());
        }
        return new Card(word, reading, meaning, example, progress, deckIds, newPickedIn);
    }

    /** This card added to {@code deck} (if {@code inDeck}) or removed from it, and no longer picked there. */
    public Card withDeck(Deck deck, boolean inDeck) {
        List<String> newDeckIds = new ArrayList<>(deckIds);
        newDeckIds.remove(deck.id());
        if (inDeck) {
            newDeckIds.add(deck.id());
        }
        Card moved = new Card(word, reading, meaning, example, progress, newDeckIds, pickedIn);
        return inDeck ? moved : moved.withPicked(deck, false);
    }

    public boolean hasReading() {
        return !reading.isEmpty();
    }

    public boolean hasExample() {
        return !example.isEmpty();
    }

    public MasteryLabel label() {
        return progress.label();
    }

    /**
     * This card with its text changed, keeping its review progress, decks, and picks.
     *
     * @throws IllegalArgumentException if the new word or meaning is blank
     */
    public Card withText(String newWord, String newReading, String newMeaning, String newExample) {
        return new Card(newWord, newReading, newMeaning, newExample, progress, deckIds, pickedIn);
    }

    public Card withAnswer(boolean knewIt) {
        return withProgress(progress.withAnswer(knewIt));
    }

    /** This card with its most recent (wrong) answer counted as right instead. */
    public Card withLastWrongAnswerCountedRight() {
        return withProgress(progress.withLastWrongAnswerCountedRight());
    }

    /** This card after a quiz answer that picked {@code picked} from {@code choices} ({@link Progress#withQuizAnswer}). */
    public Card withQuizAnswer(boolean knewIt, QuizChoice picked, List<QuizChoice> choices) {
        return withProgress(progress.withQuizAnswer(knewIt, picked, choices));
    }

    /** This card with {@code mixUps} as the words it is mixed up with. */
    public Card withMixUps(List<MixUp> mixUps) {
        return withProgress(progress.withMixUps(mixUps));
    }

    /** The words the user mixed this one up with in quizzes, and not yet cleared. */
    public List<MixUp> mixUps() {
        return progress.mixUps();
    }

    /** This card with its review history cleared, so it is New again. */
    public Card withProgressReset() {
        return withProgress(Progress.NONE);
    }

    /** A one-line summary for the word list, such as "食べる (たべる) — to eat". */
    public String summary() {
        String readingPart = hasReading() ? " (" + reading + ")" : "";
        return word + readingPart + " — " + meaning;
    }

    private Card withProgress(Progress newProgress) {
        return new Card(word, reading, meaning, example, newProgress, deckIds, pickedIn);
    }

    private static String clean(String text) {
        return text == null ? "" : text.strip();
    }
}
