package com.matt.flashcards;

/** A tab with a search box that Ctrl+F should jump to. */
interface Searchable {

    /** Puts the cursor in the search box, with its text selected so typing replaces it. */
    void focusSearch();
}
