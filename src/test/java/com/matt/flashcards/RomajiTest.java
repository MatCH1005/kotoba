package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RomajiTest {

    @Test
    void writesPlainSyllables() {
        assertEquals("sushi", Romaji.of("すし"));
        assertEquals("tsukue", Romaji.of("つくえ"));
    }

    @Test
    void combinesSmallYaYuYo() {
        assertEquals("kyou", Romaji.of("きょう"));
        assertEquals("shashin", Romaji.of("しゃしん"));
        assertEquals("ocha", Romaji.of("おちゃ"));
        assertEquals("jugyou", Romaji.of("じゅぎょう"));
    }

    @Test
    void smallTsuDoublesTheNextConsonant() {
        assertEquals("kitte", Romaji.of("きって"));
        assertEquals("matchi", Romaji.of("まっち"));
    }

    @Test
    void nBeforeAVowelGetsAnApostrophe() {
        assertEquals("kin'en", Romaji.of("きんえん"));
        assertEquals("hon", Romaji.of("ほん"));
    }

    @Test
    void particlesOnTheirOwnAreReadAsSpoken() {
        assertEquals("watashi wa gakusei desu.", Romaji.of("わたし は がくせい です。"));
        assertEquals("gakkou e iku", Romaji.of("がっこう へ いく"));
        assertEquals("mizu o nomu", Romaji.of("みず を のむ"));
        assertEquals("hana", Romaji.of("はな"), "は inside a word is still ha");
        assertEquals("ken san wa?", Romaji.of("けん さん は？"), "a particle right before punctuation");
    }

    @Test
    void readsKatakanaIncludingLongVowelsAndLoanwordSounds() {
        assertEquals("geemu", Romaji.of("ゲーム"));
        assertEquals("paatii", Romaji.of("パーティー"));
        assertEquals("fan", Romaji.of("ファン"));
    }

    @Test
    void knowsWhatCanBeReadAsWritten() {
        assertTrue(Romaji.isAllKana("ありがとう"));
        assertTrue(Romaji.isAllKana("ゲーム！"));
        assertFalse(Romaji.isAllKana("日本語"));
        assertFalse(Romaji.isAllKana("hello"));
    }
}
