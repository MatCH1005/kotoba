package com.matt.flashcards;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;

/**
 * The pages the user has been to, for the ← Back button: like a web browser, each visit to a new
 * page remembers the one before it, and going back returns to it.
 */
final class PageHistory<P> {

    /** Older pages are forgotten past this, so the history can't grow forever. */
    static final int MAX_REMEMBERED = 50;

    private final Deque<P> earlier = new ArrayDeque<>();
    private P current;

    /** Records that the user went to {@code page}; going to the page already shown does nothing. */
    void visit(P page) {
        if (page.equals(current)) {
            return;
        }
        if (current != null) {
            earlier.push(current);
            if (earlier.size() > MAX_REMEMBERED) {
                earlier.removeLast();
            }
        }
        current = page;
    }

    boolean canGoBack() {
        return !earlier.isEmpty();
    }

    /** Goes back one page and returns it, or nothing if there is no earlier page. */
    Optional<P> back() {
        if (earlier.isEmpty()) {
            return Optional.empty();
        }
        current = earlier.pop();
        return Optional.of(current);
    }
}
