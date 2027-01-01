package com.matt.flashcards;

import static com.matt.flashcards.TranslationDirection.ENGLISH_TO_JAPANESE;
import static com.matt.flashcards.TranslationDirection.JAPANESE_TO_ENGLISH;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class TranslationDirectionTest {

    @Test
    void japaneseTextIsTranslatedIntoEnglish() {
        assertEquals(JAPANESE_TO_ENGLISH, TranslationDirection.forText("明日は雨かな", ENGLISH_TO_JAPANESE));
        assertEquals(JAPANESE_TO_ENGLISH, TranslationDirection.forText("このゲームは神ゲーだ GG", ENGLISH_TO_JAPANESE));
    }

    @Test
    void englishTextIsTranslatedIntoJapanese() {
        assertEquals(ENGLISH_TO_JAPANESE, TranslationDirection.forText("good game, well played", JAPANESE_TO_ENGLISH));
        assertEquals(ENGLISH_TO_JAPANESE, TranslationDirection.forText("I love sushi and ramen 寿司", JAPANESE_TO_ENGLISH));
    }

    @Test
    void keepsTheChosenDirectionWhenItCantTell() {
        assertEquals(JAPANESE_TO_ENGLISH, TranslationDirection.forText("123 !!", JAPANESE_TO_ENGLISH));
    }
}
