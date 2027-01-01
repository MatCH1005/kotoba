package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class QuizPaneTest {

    @Test
    void theResultsSayPlainlyHowTheDecksProgressChanged() {
        assertEquals("Core 2000: 0% learned, no change", QuizPane.progressChange("Core 2000", 0, 0));
        assertEquals("Core 2000: 3% learned, up from 1%", QuizPane.progressChange("Core 2000", 1, 3));
        assertEquals("First deck: 40% learned, down from 44%", QuizPane.progressChange("First deck", 44, 40));
    }
}
