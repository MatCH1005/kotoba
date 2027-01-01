package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class PageHistoryTest {

    @Test
    void thereIsNothingToGoBackToAtTheStart() {
        PageHistory<String> history = new PageHistory<>();
        history.visit("Home");

        assertFalse(history.canGoBack());
        assertEquals(Optional.empty(), history.back());
    }

    @Test
    void goesBackThroughPagesInReverseOrder() {
        PageHistory<String> history = new PageHistory<>();
        history.visit("Home");
        history.visit("Decks");
        history.visit("Quiz");

        assertEquals(Optional.of("Decks"), history.back());
        assertEquals(Optional.of("Home"), history.back());
        assertFalse(history.canGoBack());
    }

    @Test
    void visitingTheSamePageAgainIsNotANewStep() {
        PageHistory<String> history = new PageHistory<>();
        history.visit("Home");
        history.visit("Decks");
        history.visit("Decks");

        assertEquals(Optional.of("Home"), history.back());
        assertFalse(history.canGoBack());
    }

    @Test
    void goingSomewhereNewAfterGoingBackContinuesFromThere() {
        PageHistory<String> history = new PageHistory<>();
        history.visit("Home");
        history.visit("Decks");
        history.back();
        history.visit("Quiz");

        assertEquals(Optional.of("Home"), history.back());
    }

    @Test
    void onlyTheMostRecentPagesAreRemembered() {
        PageHistory<Integer> history = new PageHistory<>();
        for (int page = 0; page <= PageHistory.MAX_REMEMBERED + 10; page++) {
            history.visit(page);
        }
        int steps = 0;
        while (history.back().isPresent()) {
            steps++;
        }

        assertEquals(PageHistory.MAX_REMEMBERED, steps);
        assertTrue(steps > 0);
    }
}
