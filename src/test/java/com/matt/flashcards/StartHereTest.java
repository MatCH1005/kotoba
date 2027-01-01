package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StartHereTest {

    @TempDir
    Path folder;

    @Test
    void aNewUserHasDoneNoSteps() {
        AppSettings settings = new AppSettings(folder.resolve("settings.json"));
        WordBank wordBank = new WordBank(new CardStore(folder.resolve("cards.json")));

        assertEquals(EnumSet.noneOf(StartHere.Step.class), StartHere.done(settings, wordBank, false));
    }

    @Test
    void eachStepIsDoneByWhatItAsksFor() throws IOException {
        AppSettings settings = new AppSettings(folder.resolve("settings.json"));
        WordBank wordBank = new WordBank(new CardStore(folder.resolve("cards.json")));

        StartHere.remember(settings, StartHere.KANA_OPENED);
        StarterDeck beginner = StarterDeck.loadAll().stream()
                .filter(deck -> deck.name().equals(StartHere.FIRST_DECK)).findFirst().orElseThrow();
        wordBank.addStarterDeck(beginner);
        assertEquals(EnumSet.of(StartHere.Step.KANA, StartHere.Step.FIRST_WORDS), StartHere.done(settings, wordBank, false));

        StartHere.remember(settings, StartHere.CARD_REVIEWED);
        // A quiz answer changes a word's label from New.
        Card first = wordBank.cards().getFirst();
        wordBank.cards().set(0, first.withAnswer(true));
        assertEquals(EnumSet.allOf(StartHere.Step.class), StartHere.done(settings, wordBank, true));
    }

    @Test
    void stepsDoneAreRememberedAfterARestart() {
        Path file = folder.resolve("settings.json");
        StartHere.remember(new AppSettings(file), StartHere.KANA_OPENED);
        WordBank wordBank = new WordBank(new CardStore(folder.resolve("cards.json")));

        assertEquals(List.of(StartHere.Step.KANA), List.copyOf(StartHere.done(new AppSettings(file), wordBank, false)));
    }
}
