package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RecentlyUsedTest {

    @TempDir
    Path folder;

    private static RecentlyUsed.Item page(NavMenu.Page page) {
        return RecentlyUsed.Item.of(page);
    }

    @Test
    void beforeAnyDeckIsOpenedTheTilesAreTheEssentialPages() {
        AppSettings settings = new AppSettings(folder.resolve("settings.json"));

        assertEquals(List.of(page(NavMenu.Page.REVIEW), page(NavMenu.Page.QUIZ), page(NavMenu.Page.GRAMMAR),
                        page(NavMenu.Page.KANA), page(NavMenu.Page.DECKS), page(NavMenu.Page.DICTIONARY),
                        page(NavMenu.Page.IMMERSION)),
                RecentlyUsed.tiles(settings, List.of()));
    }

    @Test
    void theDeckOpenedLastComesRightAfterDecksEvenAfterARestart() {
        Path file = folder.resolve("settings.json");
        AppSettings settings = new AppSettings(file);
        Deck beginner = Deck.named("Beginner essentials");
        Deck core = Deck.named("Core 2000");
        RecentlyUsed.opened(settings, core);
        RecentlyUsed.opened(settings, beginner);
        RecentlyUsed.opened(settings, core);

        List<RecentlyUsed.Item> tiles = RecentlyUsed.tiles(new AppSettings(file), List.of(beginner, core));

        // Two rows of four: the deck sits after Decks, before Dictionary and Immersion.
        assertEquals(8, tiles.size());
        assertEquals(page(NavMenu.Page.DECKS), tiles.get(4));
        assertEquals(RecentlyUsed.Item.of(core), tiles.get(5));
    }

    @Test
    void aDeletedDeckGivesWayToTheOneOpenedBeforeIt() {
        AppSettings settings = new AppSettings(folder.resolve("settings.json"));
        Deck kept = Deck.named("Kept");
        RecentlyUsed.opened(settings, kept);
        RecentlyUsed.opened(settings, Deck.named("Deleted later"));

        assertEquals(Optional.of(kept), RecentlyUsed.lastDeck(settings, List.of(kept)));
    }

    @Test
    void theGreetingFollowsTheTimeOfDay() {
        assertEquals("おはよう  Good morning", RecentlyUsed.greeting(LocalTime.of(8, 30)));
        assertEquals("こんにちは  Good afternoon", RecentlyUsed.greeting(LocalTime.of(14, 0)));
        assertEquals("こんばんは  Good evening", RecentlyUsed.greeting(LocalTime.of(21, 0)));
        assertEquals("こんばんは  Good evening", RecentlyUsed.greeting(LocalTime.of(2, 0)));
    }
}
