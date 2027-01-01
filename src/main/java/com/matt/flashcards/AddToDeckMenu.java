package com.matt.flashcards;

import java.util.List;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;

/**
 * The right-click "Add … to ▸ deck" menu for dictionary words, used by the Dictionary and
 * Translate pages, and the message shown after adding.
 */
final class AddToDeckMenu {

    private AddToDeckMenu() {
    }

    /**
     * Fills {@code menu} with "Add … to" and one item per deck for {@code selected}; picking a
     * deck adds the words and reports what happened in {@code feedback}.
     */
    static void fill(ContextMenu menu, List<DictionaryEntry> selected, WordBank wordBank, Label feedback) {
        menu.getItems().clear();
        if (selected.isEmpty()) {
            MenuItem nothing = new MenuItem(Text.get("add.selectFirst"));
            nothing.setDisable(true);
            menu.getItems().add(nothing);
            return;
        }
        String words = selected.size() == 1 ? selected.getFirst().written()
                : Text.count("count.words", selected.size());
        Menu addTo = new Menu(Text.get("add.addTo", words));
        if (wordBank.decks().isEmpty()) {
            MenuItem noDecks = new MenuItem(Text.get("add.noDecks"));
            noDecks.setDisable(true);
            addTo.getItems().add(noDecks);
        }
        for (Deck deck : wordBank.decks()) {
            MenuItem item = new MenuItem(deck.name());
            item.setOnAction(event -> add(selected, deck, wordBank, feedback));
            addTo.getItems().add(item);
        }
        menu.getItems().add(addTo);
    }

    /**
     * Fills {@code menu} for a whole sentence: one "Add to (deck)" item per deck, each listing the
     * sentence's {@code words} (and all of them at once), for when there's no single word to
     * right-click.
     */
    static void fillWithWords(ContextMenu menu, List<DictionaryEntry> words, WordBank wordBank, Label feedback) {
        menu.getItems().clear();
        if (words.isEmpty()) {
            MenuItem nothing = new MenuItem(Text.get("add.noSentenceWords"));
            nothing.setDisable(true);
            menu.getItems().add(nothing);
            return;
        }
        if (wordBank.decks().isEmpty()) {
            MenuItem noDecks = new MenuItem(Text.get("add.noDecks"));
            noDecks.setDisable(true);
            menu.getItems().add(noDecks);
            return;
        }
        for (Deck deck : wordBank.decks()) {
            Menu addTo = new Menu(Text.get("add.addToDeck", deck.name()));
            for (DictionaryEntry word : words) {
                String reading = word.readingIfDifferent();
                MenuItem item = new MenuItem(word.written() + (reading.isEmpty() ? "" : " (" + reading + ")")
                        + "  ·  " + word.firstMeaning());
                item.setOnAction(event -> add(List.of(word), deck, wordBank, feedback));
                addTo.getItems().add(item);
            }
            if (words.size() > 1) {
                MenuItem all = new MenuItem(Text.get("add.allWords", words.size()));
                all.setOnAction(event -> add(words, deck, wordBank, feedback));
                addTo.getItems().addAll(new SeparatorMenuItem(), all);
            }
            menu.getItems().add(addTo);
        }
    }

    private static void add(List<DictionaryEntry> entries, Deck deck, WordBank wordBank, Label feedback) {
        WordBank.AddResult result = wordBank.addFromDictionary(entries, deck);
        feedback.getStyleClass().removeAll("success", "error");
        feedback.getStyleClass().add(result.saved() ? "success" : "error");
        feedback.setText(message(result, entries, deck));
    }

    /** What happened when {@code entries} were added to {@code deck}, such as "Added ラーメン to First deck." */
    static String message(WordBank.AddResult result, List<DictionaryEntry> entries, Deck deck) {
        if (!result.saved()) {
            return Text.get("add.couldNotSave");
        }
        if (result.added() == 0) {
            return entries.size() == 1 ? Text.get("add.alreadyIn", entries.getFirst().written(), deck.name())
                    : Text.get("add.allAlreadyIn", deck.name());
        }
        String message = Text.get("add.added", result.added() == 1 && entries.size() == 1
                ? entries.getFirst().written()
                : Text.count("count.words", result.added()), deck.name());
        if (result.alreadyInDeck() > 0) {
            message += " " + Text.count("add.alreadyThere", result.alreadyInDeck());
        }
        return message;
    }
}
