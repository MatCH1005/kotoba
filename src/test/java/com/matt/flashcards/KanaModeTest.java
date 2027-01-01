package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class KanaModeTest {

    @Test
    void clickingOrTappingShiftCyclesThroughAllThreeModes() {
        KanaMode.Switch kanaSwitch = new KanaMode.Switch();

        assertEquals(KanaMode.LATIN, kanaSwitch.mode());
        assertEquals(KanaMode.HIRAGANA, kanaSwitch.cycle());
        assertEquals(KanaMode.KATAKANA, kanaSwitch.cycle());
        assertEquals(KanaMode.LATIN, kanaSwitch.cycle());
    }

    @Test
    void katakanaModeTypesLoanwords() {
        assertEquals("ゲーム", KanaInput.toKatakana(KanaInput.toHiragana("ge-mu")));
        assertEquals("パーティー", KanaInput.toKatakana(KanaInput.toHiragana("pa-thi-")));
        assertEquals("コンピューター", KanaInput.toKatakana(KanaInput.toHiragana("konpyu-ta-")));
    }
}
