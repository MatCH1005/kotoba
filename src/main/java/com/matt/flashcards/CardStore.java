package com.matt.flashcards;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

/** Saves the user's decks and cards to a JSON file and loads them back. */
public class CardStore {

    /** The deck that words saved before decks existed are put in. */
    static final String FIRST_DECK_NAME = "First deck";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path file;

    public CardStore(Path file) {
        this.file = file;
    }

    /** The store used by the app: a file in the user's home folder. */
    public static CardStore inHomeFolder() {
        Path folder = Path.of(System.getProperty("user.home"), ".japanese-flashcards");
        return new CardStore(folder.resolve("cards.json"));
    }

    public Path file() {
        return file;
    }

    /** Loads the saved decks and cards, or an empty library if nothing has been saved yet. */
    public Library load() throws IOException {
        if (!Files.exists(file)) {
            return Library.EMPTY;
        }
        String json = Files.readString(file, StandardCharsets.UTF_8);
        try {
            JsonElement root = JsonParser.parseString(json);
            if (root.isJsonArray()) {
                return fromCardsOnlyFormat(root);
            }
            Library library = GSON.fromJson(root, Library.class);
            return library == null ? Library.EMPTY : library;
        } catch (JsonParseException | IllegalArgumentException e) {
            throw new IOException("The saved words file is damaged: " + file, e);
        }
    }

    /**
     * Replaces the saved decks and cards. Writes to a temporary file first, so a crash mid-save
     * cannot leave a half-written file behind.
     */
    public void save(Library library) throws IOException {
        Files.createDirectories(file.getParent());
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temporary, GSON.toJson(library), StandardCharsets.UTF_8);
        Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
    }

    /**
     * Before decks existed, the file was just a list of cards. Those cards are put in a deck
     * called "First deck" so they stay grouped together.
     */
    private static Library fromCardsOnlyFormat(JsonElement root) {
        List<Card> cards = GSON.fromJson(root, new TypeToken<List<Card>>() {}.getType());
        if (cards == null || cards.isEmpty()) {
            return Library.EMPTY;
        }
        Deck firstDeck = Deck.named(FIRST_DECK_NAME);
        List<Card> cardsInDeck = cards.stream().map(card -> card.withDeck(firstDeck, true)).toList();
        return new Library(List.of(firstDeck), cardsInDeck);
    }
}
