package com.matt.flashcards;

import java.util.ResourceBundle;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.StringBinding;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.Tooltip;

/**
 * The app's own words in the chosen {@link Language}, from {@code messages.properties} (English)
 * and {@code messages_zh_TW.properties} (Traditional Chinese). A key missing from the Chinese file
 * falls back to English, so pages can be translated one at a time.
 */
final class Text {

    private static final String BUNDLE = "com.matt.flashcards.messages";
    // No fallback to the computer's own language: English must mean the English file, even on a
    // computer set to Chinese.
    private static final ResourceBundle.Control NO_FALLBACK =
            ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES);

    private static final ObjectProperty<Language> LANGUAGE = new SimpleObjectProperty<>(Language.ENGLISH);
    private static ResourceBundle bundle = load(Language.ENGLISH);

    private Text() {
    }

    private static ResourceBundle load(Language language) {
        return ResourceBundle.getBundle(BUNDLE, language.locale(), NO_FALLBACK);
    }

    /** The language shown now; pages that build their text on the fly listen to it. */
    static ReadOnlyObjectProperty<Language> languageProperty() {
        return LANGUAGE;
    }

    static Language language() {
        return LANGUAGE.get();
    }

    /** Switches every page's text to {@code language}. */
    static void setLanguage(Language language) {
        bundle = load(language);
        LANGUAGE.set(language);
    }

    /**
     * The text for {@code key} in {@code language}, whichever language is shown, for text kept in
     * both languages, such as a fetched video's description.
     */
    static String in(Language language, String key, Object... values) {
        return String.format(language.locale(), load(language).getString(key), values);
    }

    /** The text for {@code key}, with {@code values} put in its {@code %s} and {@code %d} places. */
    static String get(String key, Object... values) {
        String text = bundle.getString(key);
        return values.length == 0 ? text : String.format(language().locale(), text, values);
    }

    /** "1 word" or "5 words": the {@code key.one} text for 1 and {@code key.other} for any other count. */
    static String count(String key, long count) {
        return get(count == 1 ? key + ".one" : key + ".other", count);
    }

    /**
     * The text for {@code key}, kept up to date when the language changes, for a label that stays
     * on screen. The binding is held only by what it is bound to, so it goes away with its label.
     */
    static StringBinding bind(String key, Object... values) {
        return Bindings.createStringBinding(() -> get(key, values), LANGUAGE);
    }

    /** A label with the text for {@code key}, kept up to date when the language changes. */
    static Label label(String key) {
        Label label = new Label();
        label.textProperty().bind(bind(key));
        return label;
    }

    /** A button with the text for {@code key}, kept up to date when the language changes. */
    static Button button(String key) {
        Button button = new Button();
        button.textProperty().bind(bind(key));
        return button;
    }

    /**
     * Makes {@code dropdown} show each choice by its {@code toString()}, drawn again when the
     * language changes, for choices whose names come from this class.
     */
    static <T> void redrawOnSwitch(ComboBox<T> dropdown) {
        dropdown.setCellFactory(list -> new NameCell<>());
        dropdown.setButtonCell(new NameCell<>());
        // Fresh cells draw the names again; JavaFX keeps the old text in the cells it already has.
        LANGUAGE.addListener((observable, oldLanguage, newLanguage) -> {
            dropdown.setCellFactory(list -> new NameCell<>());
            dropdown.setButtonCell(new NameCell<>());
        });
    }

    /** One dropdown choice, shown by its {@code toString()}. */
    private static final class NameCell<T> extends ListCell<T> {

        @Override
        protected void updateItem(T item, boolean empty) {
            super.updateItem(item, empty);
            setText(empty || item == null ? null : item.toString());
        }
    }

    /** A tooltip with the text for {@code key}, kept up to date when the language changes. */
    static Tooltip tooltip(String key) {
        Tooltip tooltip = new Tooltip();
        tooltip.textProperty().bind(bind(key));
        return tooltip;
    }
}
