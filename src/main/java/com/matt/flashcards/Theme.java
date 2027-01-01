package com.matt.flashcards;

import java.util.Locale;

/**
 * The app's color themes, chosen on the Settings page (and remembered by their position, so new
 * themes go at the end). Each one but Light is a style sheet loaded after app.css that only
 * changes its named colors, so every page follows at once.
 */
enum Theme {
    LIGHT(null, "#f6f7f9", "#4f6d96"),
    DARK("dark.css", "#14171c", "#4f74aa"),
    SAKURA("sakura.css", "#faf5f6", "#b0607a"),
    MATCHA("matcha.css", "#f4f7f2", "#567f52"),
    SUNSET("sunset.css", "#faf6f1", "#bb6f3a"),
    LAVENDER("lavender.css", "#f7f6fa", "#7966a9");

    private final String styleSheet;
    private final String pageColor;
    private final String accentColor;

    Theme(String styleSheet, String pageColor, String accentColor) {
        this.styleSheet = styleSheet;
        this.pageColor = pageColor;
        this.accentColor = accentColor;
    }

    /** The style sheet with this theme's colors, or null for Light, which is app.css alone. */
    String styleSheet() {
        return styleSheet;
    }

    /** The page background and accent colors, for the little swatch on the theme's button. */
    String pageColor() {
        return pageColor;
    }

    String accentColor() {
        return accentColor;
    }

    /** The key of the theme's name in {@link Text}, such as "theme.sakura". */
    String nameKey() {
        return "theme." + name().toLowerCase(Locale.ROOT);
    }

    @Override
    public String toString() {
        return Text.get(nameKey());
    }
}
