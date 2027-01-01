package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CardStoreTest {

    @TempDir
    Path folder;

    @Test
    void loadReturnsAnEmptyLibraryBeforeAnythingIsSaved() throws IOException {
        Library library = new CardStore(folder.resolve("cards.json")).load();

        assertTrue(library.decks().isEmpty());
        assertTrue(library.cards().isEmpty());
    }

    @Test
    void savedDecksAndJapaneseCardsComeBackUnchanged() throws IOException {
        Deck chapterOne = Deck.named("Chapter 1");
        Deck verbs = Deck.named("Verbs");
        Library library = new Library(
                List.of(chapterOne, verbs),
                List.of(
                        new Card("食べる", "たべる", "to eat", "毎日ご飯を食べる。")
                                .withDeck(chapterOne, true)
                                .withDeck(verbs, true),
                        new Card("ありがとう", "", "thank you", "")));
        CardStore store = new CardStore(folder.resolve("nested").resolve("cards.json"));

        store.save(library);

        assertEquals(library, new CardStore(store.file()).load());
    }

    @Test
    void reviewProgressAndLabelsSurviveARestart() throws IOException {
        Card water = new Card("水", "みず", "water", "").withAnswer(false).withAnswer(false);
        Card cat = TestCards.withLabel(new Card("猫", "ねこ", "cat", ""), MasteryLabel.MASTERED);
        CardStore store = new CardStore(folder.resolve("cards.json"));

        store.save(new Library(List.of(), List.of(water, cat)));
        List<Card> loaded = store.load().cards();

        assertEquals(MasteryLabel.STRUGGLING, loaded.get(0).label());
        assertEquals(MasteryLabel.MASTERED, loaded.get(1).label());
    }

    @Test
    void mixUpsSurviveARestart() throws IOException {
        MixUp thisYear = new MixUp(new QuizChoice("今年", "ことし", "this year"), 2);
        Card today = new Card("今日", "きょう", "today", "").withMixUps(List.of(thisYear));
        CardStore store = new CardStore(folder.resolve("cards.json"));

        store.save(new Library(List.of(), List.of(today)));

        assertEquals(List.of(thisYear), store.load().cards().getFirst().mixUps());
    }

    @Test
    void wordsPickedToWorkOnStayPickedAfterARestart() throws IOException {
        Deck core = Deck.named("Core 2000");
        Card picked = new Card("猫", "ねこ", "cat", "").withDeck(core, true).withPicked(core, true);
        CardStore store = new CardStore(folder.resolve("cards.json"));

        store.save(new Library(List.of(core), List.of(picked)));

        assertTrue(store.load().cards().getFirst().isPickedIn(core));
    }

    @Test
    void thePracticeLogSurvivesARestart() throws IOException {
        CardStore store = new CardStore(folder.resolve("cards.json"));
        Map<String, PracticeLog.Day> practice = Map.of(
                "2026-10-12", new PracticeLog.Day(10, 8), "2026-10-13", new PracticeLog.Day(3, 3));

        store.save(new Library(List.of(), List.of(), practice));

        assertEquals(practice, store.load().practice());
    }

    @Test
    void filesSavedBeforeThePracticeLogExistedLoadWithAnEmptyLog() throws IOException {
        Path file = folder.resolve("cards.json");
        Files.writeString(file, "{\"decks\": [], \"cards\": []}");

        assertTrue(new CardStore(file).load().practice().isEmpty());
    }

    @Test
    void wordsSavedBeforeDecksExistedGoIntoFirstDeck() throws IOException {
        Path file = folder.resolve("cards.json");
        Files.writeString(file, """
                [
                  {"word": "食べる", "reading": "たべる", "meaning": "to eat", "example": ""},
                  {"word": "水", "reading": "みず", "meaning": "water", "example": "",
                   "progress": {"timesCorrect": 0, "timesWrong": 2, "recentAnswers": [false, false]}}
                ]
                """);

        Library library = new CardStore(file).load();

        assertEquals(1, library.decks().size());
        Deck firstDeck = library.decks().getFirst();
        assertEquals("First deck", firstDeck.name());
        assertEquals(2, library.cards().size());
        assertTrue(library.cards().stream().allMatch(card -> card.isIn(firstDeck)));
        assertEquals(MasteryLabel.NEW, library.cards().get(0).label());
        assertEquals(MasteryLabel.STRUGGLING, library.cards().get(1).label());
    }

    @Test
    void savingAgainReplacesTheOldData() throws IOException {
        CardStore store = new CardStore(folder.resolve("cards.json"));
        store.save(new Library(List.of(Deck.named("Old")), List.of(new Card("猫", "ねこ", "cat", ""))));
        Library newer = new Library(List.of(), List.of(new Card("犬", "いぬ", "dog", "")));
        store.save(newer);

        assertEquals(newer, store.load());
    }

    @Test
    void damagedFileIsReportedAsAnIoError() throws IOException {
        Path file = folder.resolve("cards.json");
        Files.writeString(file, "this is not json [");

        assertThrows(IOException.class, () -> new CardStore(file).load());
    }
}
