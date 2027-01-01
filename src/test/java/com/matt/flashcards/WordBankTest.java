package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WordBankTest {

    @TempDir
    Path folder;

    private CardStore store;
    private WordBank wordBank;

    @BeforeEach
    void setUp() {
        store = new CardStore(folder.resolve("cards.json"));
        wordBank = new WordBank(store);
    }

    private Card cardNamed(String word) {
        return wordBank.cards().stream()
                .filter(card -> card.word().equals(word))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void createdDecksAreSaved() throws IOException {
        Deck deck = wordBank.createDeck("  Chapter 1 ");

        assertEquals("Chapter 1", deck.name());
        assertEquals(List.of(deck), store.load().decks());
    }

    @Test
    void deckNamesMustBeNonBlankAndUnique() {
        wordBank.createDeck("Verbs");

        assertThrows(IllegalArgumentException.class, () -> wordBank.createDeck("   "));
        assertThrows(IllegalArgumentException.class, () -> wordBank.createDeck("verbs"));
        assertEquals(1, wordBank.decks().size());
    }

    @Test
    void renamingADeckKeepsItsWords() {
        Deck deck = wordBank.createDeck("Chapter 1");
        wordBank.cards().add(new Card("猫", "ねこ", "cat", "").withDeck(deck, true));

        Deck renamed = wordBank.renameDeck(deck, "Animals");

        assertEquals("Animals", wordBank.decks().getFirst().name());
        assertTrue(cardNamed("猫").isIn(renamed));
    }

    @Test
    void aDeckCanBeRenamedToADifferentCapitalizationOfItsOwnName() {
        Deck deck = wordBank.createDeck("verbs");

        assertEquals("Verbs", wordBank.renameDeck(deck, "Verbs").name());
    }

    @Test
    void wordsAreCountedPerDeck() {
        Deck chapterOne = wordBank.createDeck("Chapter 1");
        Deck verbs = wordBank.createDeck("Verbs");
        wordBank.cards().addAll(
                new Card("食べる", "たべる", "to eat", "").withDeck(chapterOne, true),
                new Card("猫", "ねこ", "cat", "").withDeck(chapterOne, true),
                new Card("飲む", "のむ", "to drink", "").withDeck(verbs, true));

        assertEquals(2, wordBank.countWordsIn(chapterOne));
        assertEquals(1, wordBank.countWordsIn(verbs));
    }

    @Test
    void severalSelectedWordsCanBeDeletedAtOnce() throws IOException {
        Card cat = new Card("猫", "ねこ", "cat", "");
        Card dog = new Card("犬", "いぬ", "dog", "");
        Card water = new Card("水", "みず", "water", "");
        Card school = new Card("学校", "がっこう", "school", "");
        wordBank.cards().addAll(cat, dog, water, school);

        int deleted = wordBank.deleteCards(List.of(school, cat, water));

        assertEquals(3, deleted);
        assertEquals(List.of(dog), wordBank.cards());
        assertEquals(List.of(dog), store.load().cards());
    }

    @Test
    void importedCardsAreAddedAndSaved() throws IOException {
        Deck deck = wordBank.createDeck("Import test");
        List<Card> imported = List.of(
                new Card("猫", "ねこ", "cat", "").withDeck(deck, true),
                new Card("犬", "いぬ", "dog", "").withDeck(deck, true));

        assertTrue(wordBank.addCards(imported));

        assertEquals(2, wordBank.countWordsIn(deck));
        assertEquals(imported, store.load().cards());
    }

    @Test
    void dictionaryWordsAreAddedWithTheirReadingAndMeaningAsNew() throws IOException {
        Deck deck = wordBank.createDeck("First deck");
        DictionaryEntry eat = new DictionaryEntry("食べる", "たべる", PartOfSpeech.VERB, true, "to eat; to live on");
        DictionaryEntry thanks = new DictionaryEntry("ありがとう", "ありがとう", PartOfSpeech.EXPRESSION, true, "thank you");

        WordBank.AddResult result = wordBank.addFromDictionary(List.of(eat, thanks), deck);

        assertEquals(new WordBank.AddResult(2, 0, true), result);
        assertEquals(new Card("食べる", "たべる", "to eat; to live on", "").withDeck(deck, true), cardNamed("食べる"));
        assertEquals("", cardNamed("ありがとう").reading(), "a kana word's reading would just repeat it");
        assertEquals(MasteryLabel.NEW, cardNamed("食べる").label());
        assertEquals(2, store.load().cards().size());
    }

    @Test
    void addingAWordAlreadyInTheDeckDoesNotDuplicateIt() {
        Deck deck = wordBank.createDeck("First deck");
        DictionaryEntry eat = new DictionaryEntry("食べる", "たべる", PartOfSpeech.VERB, true, "to eat");
        wordBank.addFromDictionary(List.of(eat), deck);

        WordBank.AddResult again = wordBank.addFromDictionary(List.of(eat), deck);

        assertEquals(new WordBank.AddResult(0, 1, true), again);
        assertEquals(1, wordBank.cards().size());
    }

    @Test
    void addingAWordTheUserHasInAnotherDeckKeepsItsProgress() {
        Deck firstDeck = wordBank.createDeck("First deck");
        Deck verbs = wordBank.createDeck("Verbs");
        wordBank.cards().add(new Card("食べる", "たべる", "to eat", "").withDeck(firstDeck, true).withAnswer(true));

        wordBank.addFromDictionary(
                List.of(new DictionaryEntry("食べる", "たべる", PartOfSpeech.VERB, true, "to eat")), verbs);

        assertEquals(1, wordBank.cards().size());
        assertTrue(cardNamed("食べる").isIn(firstDeck));
        assertTrue(cardNamed("食べる").isIn(verbs));
        assertEquals(MasteryLabel.LEARNING, cardNamed("食べる").label());
    }

    @Test
    void deletingAWordThatIsAlreadyGoneDoesNothing() {
        Card cat = new Card("猫", "ねこ", "cat", "");
        wordBank.cards().add(cat);

        assertEquals(0, wordBank.deleteCards(List.of(new Card("犬", "いぬ", "dog", ""))));
        assertEquals(List.of(cat), wordBank.cards());
    }

    @Test
    void deletingADeckDeletesOnlyTheWordsThatAreInNoOtherDeck() throws IOException {
        Deck firstDeck = wordBank.createDeck("First deck");
        Deck chapterOne = wordBank.createDeck("Chapter 1");
        wordBank.cards().addAll(
                new Card("猫", "ねこ", "cat", "").withDeck(chapterOne, true),
                new Card("犬", "いぬ", "dog", "").withDeck(chapterOne, true),
                new Card("食べる", "たべる", "to eat", "")
                        .withDeck(firstDeck, true)
                        .withDeck(chapterOne, true),
                new Card("水", "みず", "water", "").withDeck(firstDeck, true));

        assertEquals(2, wordBank.countWordsOnlyIn(chapterOne));
        wordBank.deleteDeck(chapterOne);

        assertEquals(List.of(firstDeck), wordBank.decks());
        assertEquals(List.of("食べる", "水"), wordBank.cards().stream().map(Card::word).toList());
        assertFalse(cardNamed("食べる").isIn(chapterOne));
        assertTrue(cardNamed("食べる").isIn(firstDeck));
        assertEquals(new Library(wordBank.decks(), wordBank.cards()), store.load());
    }
}
