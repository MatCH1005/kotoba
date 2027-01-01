package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class JapaneseDictionaryTest {

    private static DictionaryEntry entry(String written, String reading, boolean common, String meaning) {
        return new DictionaryEntry(written, reading, PartOfSpeech.NOUN, common, meaning);
    }

    private static final JapaneseDictionary SMALL = new JapaneseDictionary(List.of(
            entry("食べ物", "たべもの", true, "food"),
            entry("食べる", "たべる", true, "to eat; to live on"),
            entry("劇場", "げきじょう", true, "theater; theatre"),
            entry("食い物", "くいもの", false, "food; something to eat"),
            entry("コーヒー", "コーヒー", true, "coffee"),
            entry("猫", "ねこ", true, "cat"),
            entry("ネコポス", "ネコポス", false, "Nekopos (parcel delivery service)"),
            entry("今日は", "こんにちは", true, "hello")), Map.of());

    private static List<String> words(String query) {
        return SMALL.search(query, 10).shown().stream().map(DictionaryEntry::written).toList();
    }

    @Test
    void romajiThatMatchesNoEnglishIsSearchedAsKana() {
        JapaneseDictionary.SearchResult taberu = SMALL.searchAllowingRomaji("taberu", 10);
        assertEquals("食べる", taberu.shown().getFirst().written());
        assertEquals("たべる", taberu.readAs());
        assertEquals("劇場", SMALL.searchAllowingRomaji("gekijou", 10).shown().getFirst().written());
    }

    @Test
    void romajiReadingBeatsEnglishThatOnlyContainsTheLetters() {
        // "Nekopos" contains "neko", but 猫 is read exactly ねこ.
        assertEquals("猫", SMALL.searchAllowingRomaji("neko", 10).shown().getFirst().written());
    }

    @Test
    void romajiWaAtTheEndAlsoFindsHa() {
        JapaneseDictionary.SearchResult hello = SMALL.searchAllowingRomaji("konnichiwa", 10);
        assertEquals("今日は", hello.shown().getFirst().written());
        assertEquals("こんにちは", hello.readAs());
    }

    @Test
    void englishStillComesFirstWhenItMatches() {
        JapaneseDictionary.SearchResult food = SMALL.searchAllowingRomaji("food", 10);
        assertEquals("", food.readAs());
        assertEquals("食べ物", food.shown().getFirst().written());
    }

    @Test
    void findsWordsByJapaneseKanaOrEnglish() {
        assertEquals("食べる", words("食べる").getFirst());
        assertEquals("食べる", words("たべる").getFirst());
        assertEquals(List.of("コーヒー"), words("こーひー"));
    }

    @Test
    void exactMeaningsComeBeforeWordsThatOnlyContainTheSearch() {
        // "eat" is exactly 食べる ("to eat"); 食い物 and 劇場 (thEATer) only contain it.
        List<String> found = words("eat");

        assertEquals("食べる", found.getFirst());
        assertEquals(3, found.size());
    }

    @Test
    void commonWordsComeBeforeRareOnesThatMatchEquallyWell() {
        assertEquals(List.of("食べ物", "食い物"), words("food"));
    }

    @Test
    void aWordWithJustThatMeaningComesBeforeOneWithSeveral() {
        JapaneseDictionary dictionary = new JapaneseDictionary(List.of(
                entry("喫する", "きっする", true, "to eat; to drink; to smoke"),
                entry("食べる", "たべる", true, "to eat")), Map.of());

        assertEquals("食べる", dictionary.search("eat", 5).shown().getFirst().written());
    }

    @Test
    void reportsHowManyMatchedWhenThereAreMoreThanShown() {
        JapaneseDictionary.SearchResult result = SMALL.search("食", 1);

        assertEquals(1, result.shown().size());
        assertEquals(3, result.totalMatches());
    }

    @Test
    void aBlankSearchFindsNothing() {
        assertTrue(SMALL.search("  ", 10).shown().isEmpty());
    }

    @Test
    void theBundledDictionaryHasTheWholeOfJmdict() throws IOException {
        JapaneseDictionary full = JapaneseDictionary.load();

        assertTrue(full.size() > 200_000, "size " + full.size());
        // 食う also means exactly "to eat" and is just as common, so 食べる is near the top, not
        // necessarily first: the data marks words as common or not, without finer frequency.
        List<DictionaryEntry> top = full.search("to eat", 5).shown();
        assertTrue(top.stream().anyMatch(entry -> entry.written().equals("食べる")
                && entry.reading().equals("たべる")), "top results: " + top);
    }
}
