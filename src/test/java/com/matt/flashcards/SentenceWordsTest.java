package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SentenceWordsTest {

    private static SentenceWords words;

    @BeforeAll
    static void loadTheRealDictionary() throws IOException {
        words = JapaneseDictionary.load().sentenceWords();
    }

    private static List<String> dictionaryForms(String sentence) {
        return words.wordsIn(sentence).stream().map(found -> found.entry().written()).toList();
    }

    @Test
    void splitsASentenceIntoItsWordsAndSkipsParticles() {
        assertEquals(List.of("今日", "友達", "ラーメン", "食べる"), dictionaryForms("今日は友達とラーメンを食べた"));
    }

    @Test
    void givesTheAsWrittenFormAndTheMeaning() {
        SentenceWords.Found eaten = words.wordsIn("ラーメンを食べた").getLast();

        assertEquals("食べた", eaten.asWritten());
        assertEquals("たべる", eaten.entry().reading());
        assertTrue(eaten.entry().meaning().contains("to eat"));
    }

    @Test
    void undoesPoliteNegativeAndAdjectiveEndings() {
        assertEquals(List.of("映画", "見る"), dictionaryForms("映画を見ませんでした"));
        assertEquals(List.of("学校", "行く"), dictionaryForms("学校に行きたい"));
        assertEquals(List.of("高い"), dictionaryForms("高くない"));
    }

    @Test
    void listsEachWordOnceAndIgnoresPunctuationAndLetters() {
        assertEquals(List.of("猫", "好き"), dictionaryForms("猫が好き！猫が好き。GG"));
    }

    @Test
    void anEmptyOrEnglishTextHasNoWords() {
        assertEquals(List.of(), dictionaryForms(""));
        assertEquals(List.of(), dictionaryForms("hello"));
    }

    @Test
    void undoesEndingsStepByStep() {
        assertTrue(SentenceWords.dictionaryForms("食べませんでした").contains("食べる"));
        assertTrue(SentenceWords.dictionaryForms("行った").contains("行く"));
    }

    private static String hiragana(String sentence) {
        return words.readingOf(sentence).hiragana();
    }

    @Test
    void readsASentenceWordByWordWithParticlesSeparate() {
        SentenceWords.Reading reading = words.readingOf("今日は友達とラーメンを食べた");

        assertEquals("きょう は ともだち と らーめん を たべた", reading.hiragana());
        assertTrue(reading.allFound());
        assertEquals("kyou wa tomodachi to raamen o tabeta", Romaji.of(reading.hiragana()));
    }

    @Test
    void conjugatedWordsKeepTheirEndingAsWritten() {
        assertEquals("えいが を みませんでした", hiragana("映画を見ませんでした"));
        assertEquals("がっこう に いきたい", hiragana("学校に行きたい"));
        assertEquals("たかくない", hiragana("高くない"));
        // 行く is tried first for った, but other verbs ending that way still find their own word.
        assertEquals("いった", hiragana("言った"));
        assertEquals(List.of("買う"), dictionaryForms("買った"));
    }

    @Test
    void kuruChangesItsReadingWithItsEnding() {
        assertEquals("きた", hiragana("来た"));
        assertEquals("こない", hiragana("来ない"));
    }

    @Test
    void punctuationStaysAndRomajiReadsItNaturally() {
        String reading = hiragana("昨日、学校に行った。");

        assertEquals("kinou, gakkou ni itta.", Romaji.of(reading));
    }

    @Test
    void kanaIsKeptAndKatakanaBecomesHiragana() {
        assertEquals("げーむ を しよう", hiragana("ゲームをしよう"));
    }

    @Test
    void kanjiTheDictionaryDoesNotKnowAreLeftAsWrittenAndFlagged() {
        SentenceWords.Reading reading = words.readingOf("彁彁さんは学生です");

        assertTrue(reading.hiragana().startsWith("彁彁 "), reading.hiragana());
        assertTrue(reading.hiragana().endsWith("がくせい です"), reading.hiragana());
        assertFalse(reading.allFound());
    }
}
