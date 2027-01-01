package com.matt.flashcards;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/**
 * The user's decks and cards, shared by both tabs, with the operations that change them. Every
 * change is saved right away; if saving fails, an error dialog is shown and the change stays in
 * memory so the next save can retry.
 */
class WordBank {

    private final ObservableList<Deck> decks = FXCollections.observableArrayList();
    private final ObservableList<Card> cards = FXCollections.observableArrayList();
    private final CardStore store;
    private PracticeLog practiceLog = new PracticeLog();

    WordBank(CardStore store) {
        this.store = store;
    }

    ObservableList<Deck> decks() {
        return decks;
    }

    ObservableList<Card> cards() {
        return cards;
    }

    /** Loads saved decks and cards, showing an error dialog and starting empty if loading fails. */
    void load() {
        try {
            Library library = store.load();
            decks.setAll(library.decks());
            cards.setAll(library.cards());
            practiceLog = PracticeLog.fromSaved(library.practice());
        } catch (IOException e) {
            FlashcardsApp.showError(
                    Text.get("wordBank.loadFailed"), Text.get("wordBank.loadFailedDetails", e.getMessage()));
        }
    }

    /** Saves all decks and cards, showing an error dialog and returning false if saving fails. */
    boolean save() {
        try {
            store.save(new Library(decks, cards, practiceLog.toSaved()));
            return true;
        } catch (IOException e) {
            FlashcardsApp.showError(
                    Text.get("wordBank.saveFailed"), Text.get("wordBank.saveFailedDetails", store.file(), e.getMessage()));
            return false;
        }
    }

    /**
     * Creates a deck.
     *
     * @throws IllegalArgumentException if the name is blank or another deck already has it
     */
    Deck createDeck(String name) {
        Deck deck = Deck.named(name);
        requireUniqueName(deck.name(), null);
        decks.add(deck);
        save();
        return deck;
    }

    /**
     * Renames a deck.
     *
     * @throws IllegalArgumentException if the name is blank or another deck already has it
     */
    Deck renameDeck(Deck deck, String newName) {
        Deck renamed = deck.withName(newName);
        requireUniqueName(renamed.name(), deck);
        decks.set(decks.indexOf(deck), renamed);
        save();
        return renamed;
    }

    int countWordsIn(Deck deck) {
        return (int) cards.stream().filter(card -> card.isIn(deck)).count();
    }

    /** How many words would be deleted along with {@code deck}: those in no other deck. */
    int countWordsOnlyIn(Deck deck) {
        return (int) cards.stream().filter(card -> isOnlyIn(card, deck)).count();
    }

    /**
     * Deletes a deck. Its words that are in no other deck are deleted too; words that are also in
     * other decks stay there.
     */
    void deleteDeck(Deck deck) {
        cards.removeIf(card -> isOnlyIn(card, deck));
        cards.replaceAll(card -> card.isIn(deck) ? card.withDeck(deck, false) : card);
        decks.remove(deck);
        save();
    }

    /** How many quiz questions were answered (and right) each day. */
    PracticeLog practiceLog() {
        return practiceLog;
    }

    /** How many quiz questions (word or grammar) were answered today, for the daily goal. */
    int answeredToday() {
        return practiceLog.dayOn(LocalDate.now()).answered();
    }

    /** Records one quiz answer for today's practice; saved with the next save. */
    void recordQuizAnswer(boolean right) {
        practiceLog.recordAnswer(LocalDate.now(), right);
    }

    /** Turns one of today's wrong quiz answers into a right one, for "count as right". */
    void recordCountedAsRight() {
        practiceLog.countOneAsRight(LocalDate.now());
    }

    /** What happened when dictionary words were added to a deck. */
    record AddResult(int added, int alreadyInDeck, boolean saved) {
    }

    /**
     * What adding a whole deck of words did (a starter deck or an Anki deck): the deck its words
     * are in, how many words were new, and how many the user already had (those joined the deck,
     * keeping their progress).
     */
    record DeckAddResult(Deck deck, int newWords, int alreadyHad, boolean saved) {
    }

    /**
     * Adds a starter deck's words as a deck of the same name, all New. Adding it again fills in
     * any of its words missing from that deck. Words the user already has (same word and
     * reading) aren't copied; the existing card joins the deck. If saving fails, nothing changes.
     */
    DeckAddResult addStarterDeck(StarterDeck starter) {
        Deck deck = deckNamed(starter.name()).orElseGet(() -> Deck.named(starter.name()));
        List<Card> words = starter.words().stream()
                .map(word -> new Card(word.word(), word.reading(), word.meaning(), "").withDeck(deck, true))
                .toList();
        return addAsDeck(deck, words);
    }

    /** The deck with this name (ignoring case), if the user has one. */
    Optional<Deck> deckNamed(String name) {
        return decks.stream().filter(existing -> existing.name().equalsIgnoreCase(name.strip())).findFirst();
    }

    /**
     * Adds {@code words}, already marked as in {@code deck}, creating the deck if the user doesn't
     * have it yet. Words the user already has (same word and reading) aren't copied; the existing
     * card joins the deck instead. If saving fails, nothing changes.
     */
    DeckAddResult addAsDeck(Deck deck, List<Card> words) {
        List<Deck> decksBefore = List.copyOf(decks);
        List<Card> cardsBefore = List.copyOf(cards);
        if (!decks.contains(deck)) {
            decks.add(deck);
        }
        int newWords = 0;
        int alreadyHad = 0;
        for (Card word : words) {
            int existing = indexOf(word.word(), word.reading());
            if (existing < 0) {
                cards.add(word);
                newWords++;
            } else {
                alreadyHad++;
                if (!cards.get(existing).isIn(deck)) {
                    cards.set(existing, cards.get(existing).withDeck(deck, true));
                }
            }
        }
        if (!save()) {
            cards.setAll(cardsBefore);
            decks.setAll(decksBefore);
            return new DeckAddResult(deck, 0, 0, false);
        }
        return new DeckAddResult(deck, newWords, alreadyHad, true);
    }

    /**
     * Adds dictionary words to {@code deck}, with their readings and meanings filled in, and saves.
     * A word the user already has (same word and reading) is not copied; the existing card is put
     * in this deck too, so its quiz progress carries over. If saving fails, nothing changes.
     */
    AddResult addFromDictionary(List<DictionaryEntry> entries, Deck deck) {
        List<Card> before = List.copyOf(cards);
        int added = 0;
        int alreadyInDeck = 0;
        for (DictionaryEntry entry : entries) {
            int existing = indexOf(entry.written(), entry.readingIfDifferent());
            if (existing < 0) {
                cards.add(entry.toCard(deck));
                added++;
            } else if (cards.get(existing).isIn(deck)) {
                alreadyInDeck++;
            } else {
                cards.set(existing, cards.get(existing).withDeck(deck, true));
                added++;
            }
        }
        if (added > 0 && !save()) {
            cards.setAll(before);
            return new AddResult(0, alreadyInDeck, false);
        }
        return new AddResult(added, alreadyInDeck, true);
    }

    /** Where the card with this word and reading is, or -1 if the user doesn't have it. */
    private int indexOf(String word, String reading) {
        for (int i = 0; i < cards.size(); i++) {
            if (cards.get(i).word().equals(word) && cards.get(i).reading().equals(reading)) {
                return i;
            }
        }
        return -1;
    }

    /** Adds cards and saves; if saving fails, the cards are taken out again and false returned. */
    boolean addCards(List<Card> newCards) {
        int sizeBefore = cards.size();
        cards.addAll(newCards);
        if (!save()) {
            cards.remove(sizeBefore, cards.size());
            return false;
        }
        return true;
    }

    /**
     * Deletes the given cards and saves. If saving fails, the cards are put back where they were.
     *
     * @return how many cards were deleted, or -1 if saving failed and nothing was deleted
     */
    int deleteCards(List<Card> toDelete) {
        // Delete from the end of the list so the positions of earlier cards stay valid.
        List<Integer> positions = toDelete.stream()
                .map(cards::indexOf)
                .filter(index -> index >= 0)
                .distinct()
                .sorted(Comparator.reverseOrder())
                .toList();
        List<Card> removed = new ArrayList<>();
        for (int index : positions) {
            removed.add(cards.remove(index));
        }
        if (!save()) {
            for (int i = removed.size() - 1; i >= 0; i--) {
                cards.add(positions.get(i), removed.get(i));
            }
            return -1;
        }
        return removed.size();
    }

    /**
     * Picks {@code toChange} as words to work on in {@code deck} (or stops, if not {@code picked})
     * and saves, putting them back as they were if saving fails.
     *
     * @return whether the change was saved
     */
    boolean setPicked(List<Card> toChange, Deck deck, boolean picked) {
        List<Card> before = List.copyOf(cards);
        for (Card card : toChange) {
            int index = cards.indexOf(card);
            if (index >= 0) {
                cards.set(index, card.withPicked(deck, picked));
            }
        }
        if (!save()) {
            cards.setAll(before);
            return false;
        }
        return true;
    }

    private static boolean isOnlyIn(Card card, Deck deck) {
        return card.isIn(deck) && card.deckIds().size() == 1;
    }

    private void requireUniqueName(String name, Deck ignoring) {
        for (Deck other : decks) {
            if (!other.equals(ignoring) && other.name().equalsIgnoreCase(name)) {
                throw new IllegalArgumentException(Text.get("deck.taken", name));
            }
        }
    }
}
