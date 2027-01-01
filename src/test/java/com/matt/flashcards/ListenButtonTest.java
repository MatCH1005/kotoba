package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ListenButtonTest {

    @Test
    void readsTheKanaReadingSoKanjiAreNeverMispronounced() {
        // 今日 alone could be read こんにち by the voice; the reading makes it きょう.
        assertEquals("きょう", ListenButton.speakable("今日", "きょう"));
    }

    @Test
    void readsTheWordItselfWhenItHasNoReading() {
        assertEquals("ラーメン", ListenButton.speakable("ラーメン", ""));
        assertEquals("ねこ", ListenButton.speakable("ねこ", null));
    }
}
