package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class KanaInputTest {

    @Test
    void turnsRomajiIntoHiragana() {
        assertEquals("ねこ", KanaInput.toHiragana("neko"));
        assertEquals("ありがとう", KanaInput.toHiragana("arigatou"));
        assertEquals("しつもん", KanaInput.toHiragana("shitsumonn"));
    }

    @Test
    void combinesSmallYaYuYo() {
        assertEquals("きょう", KanaInput.toHiragana("kyou"));
        assertEquals("じゅぎょう", KanaInput.toHiragana("jugyou"));
        assertEquals("おちゃ", KanaInput.toHiragana("ocha"));
        assertEquals("しゃしん", KanaInput.toHiragana("shashinn"));
    }

    @Test
    void doubledConsonantsBecomeASmallTsu() {
        assertEquals("きって", KanaInput.toHiragana("kitte"));
        assertEquals("まっちゃ", KanaInput.toHiragana("matcha"));
        assertEquals("がっこう", KanaInput.toHiragana("gakkou"));
    }

    @Test
    void nBecomesNOnlyWhenItCantStartTheNextSound() {
        assertEquals("せんせい", KanaInput.toHiragana("sensei"), "n before a consonant");
        assertEquals("きんえん", KanaInput.toHiragana("kin'enn"), "n' before a vowel");
        assertEquals("かな", KanaInput.toHiragana("kana"), "n before a vowel starts な");
        assertEquals("ほn", KanaInput.toHiragana("hon"), "a last n waits: it could still become の");
    }

    @Test
    void halfTypedSoundsWaitForTheNextLetter() {
        assertEquals("ねk", KanaInput.toHiragana("nek"));
        assertEquals("きsh", KanaInput.toHiragana("kish"));
    }

    @Test
    void longVowelsParticlesAndPunctuation() {
        assertEquals("らーめん。", KanaInput.toHiragana("ra-menn."));
        assertEquals("ほんを", KanaInput.toHiragana("honnwo"));
    }

    @Test
    void keepsWhatIsNotRomaji() {
        assertEquals("2こ", KanaInput.toHiragana("2ko"));
    }

    @Test
    void aWholeWordOfRomajiBecomesHiraganaForSearching() {
        assertEquals(Optional.of("たべる"), KanaInput.romajiAsHiragana("taberu"));
        assertEquals(Optional.of("こんにちは"), KanaInput.romajiAsHiragana("Konnichiha "));
        // A final n is ん, since nothing more will be typed.
        assertEquals(Optional.of("ほん"), KanaInput.romajiAsHiragana("hon"));
        // Not romaji: English letters that don't make kana, numbers, or Japanese already.
        assertEquals(Optional.empty(), KanaInput.romajiAsHiragana("xyz"));
        assertEquals(Optional.empty(), KanaInput.romajiAsHiragana("2ko"));
        assertEquals(Optional.empty(), KanaInput.romajiAsHiragana("ねこ"));
    }
}
