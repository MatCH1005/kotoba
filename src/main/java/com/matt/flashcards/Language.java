package com.matt.flashcards;

import java.util.Locale;

/**
 * The languages the app's own text comes in, chosen on the Settings page (and remembered by their
 * position, so new languages go at the end). Japanese stays Japanese in every one of them.
 */
enum Language {
    ENGLISH("English", Locale.ENGLISH),
    TRADITIONAL_CHINESE("繁體中文", Locale.TRADITIONAL_CHINESE);

    private final String ownName;
    private final Locale locale;

    Language(String ownName, Locale locale) {
        this.ownName = ownName;
        this.locale = locale;
    }

    /** The language's name in itself, so someone who reads only that language can find it. */
    String ownName() {
        return ownName;
    }

    Locale locale() {
        return locale;
    }

    @Override
    public String toString() {
        return ownName;
    }
}
