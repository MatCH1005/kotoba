package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StarterDeckTest {

    private static StarterDeck beginner;

    @TempDir
    Path folder;

    @BeforeAll
    static void loadTheBundledDecks() throws IOException {
        beginner = StarterDeck.loadAll().getFirst();
    }

    @Test
    void beginnerEssentialsHasAboutOneHundredFiftyDifferentWords() {
        assertEquals("Beginner essentials", beginner.name());
        assertTrue(beginner.words().size() >= 140, beginner.words().size() + " words");
        assertEquals(beginner.words().size(),
                new HashSet<>(beginner.words().stream().map(StarterDeck.Word::word).toList()).size(), "no repeats");
        for (StarterDeck.Word word : beginner.words()) {
            assertFalse(word.meaning().isBlank(), word.word());
        }
    }

    @Test
    void everyWordAndReadingIsInTheDictionary() throws IOException {
        JapaneseDictionary dictionary = JapaneseDictionary.load();
        List<String> notFound = new ArrayList<>();
        for (StarterDeck.Word word : beginner.words()) {
            // する verbs are listed in the dictionary as their noun: 勉強する as 勉強.
            String written = word.word().endsWith("する") && word.word().length() > 2
                    ? word.word().substring(0, word.word().length() - 2) : word.word();
            String reading = word.reading().isEmpty() ? written
                    : word.reading().endsWith("する") ? word.reading().substring(0, word.reading().length() - 2)
                    : word.reading();
            boolean found = dictionary.search(written, 300).shown().stream()
                    .anyMatch(entry -> (entry.written().equals(written) || entry.reading().equals(written))
                            && Romaji.toHiragana(entry.reading()).equals(Romaji.toHiragana(reading)));
            // The bundled dictionary keeps one reading per word (四 し, 七 しち), but beginners count with
            // よん and なな, so those two readings are kept on purpose.
            boolean knownException = word.word().equals("四") || word.word().equals("七");
            if (!found && !knownException) {
                notFound.add(word.word() + " (" + reading + ")");
            }
        }
        assertEquals(List.of(), notFound, "words or readings the dictionary doesn't have");
    }

    @Test
    void addingTheDeckMakesItWithItsWordsAllNew() {
        WordBank wordBank = new WordBank(new CardStore(folder.resolve("cards.json")));

        WordBank.DeckAddResult result = wordBank.addStarterDeck(beginner);

        assertTrue(result.saved());
        assertEquals(beginner.words().size(), result.newWords());
        assertEquals(beginner.words().size(), wordBank.countWordsIn(result.deck()));
        assertTrue(wordBank.cards().stream().allMatch(card -> card.label() == MasteryLabel.NEW));
    }

    @Test
    void aWordYouAlreadyHaveJoinsTheDeckWithoutASecondCopy() {
        WordBank wordBank = new WordBank(new CardStore(folder.resolve("cards.json")));
        Deck mine = wordBank.createDeck("My words");
        wordBank.addCards(List.of(new Card("ありがとう", "", "thanks", "").withDeck(mine, true)));

        WordBank.DeckAddResult result = wordBank.addStarterDeck(beginner);

        assertEquals(1, result.alreadyHad());
        assertEquals(1, wordBank.cards().stream().filter(card -> card.word().equals("ありがとう")).count());
        Card thanks = wordBank.cards().stream().filter(card -> card.word().equals("ありがとう")).findFirst().orElseThrow();
        assertTrue(thanks.isIn(mine) && thanks.isIn(result.deck()), "in both decks");
    }

    @Test
    void addingItAgainDoesNotMakeASecondDeckOrCopies() {
        WordBank wordBank = new WordBank(new CardStore(folder.resolve("cards.json")));
        wordBank.addStarterDeck(beginner);

        WordBank.DeckAddResult again = wordBank.addStarterDeck(beginner);

        assertEquals(0, again.newWords());
        assertEquals(1, wordBank.decks().size());
        assertEquals(beginner.words().size(), wordBank.cards().size());
    }
}
