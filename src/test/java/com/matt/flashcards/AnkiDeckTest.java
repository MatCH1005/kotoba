package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.luben.zstd.ZstdOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AnkiDeckTest {

    private static final String SEPARATOR = "\u001f";

    @TempDir
    Path folder;

    @Test
    void readsAnOlderDeckWithItsFieldsDeckNameAndPlainText() throws Exception {
        Path database = folder.resolve("old.db");
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + database);
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE col (models TEXT, decks TEXT)");
            statement.execute("CREATE TABLE notes (id INTEGER, mid INTEGER, flds TEXT)");
            statement.execute("CREATE TABLE cards (id INTEGER, nid INTEGER, did INTEGER)");
            statement.execute("INSERT INTO col VALUES ("
                    + "'{\"7\": {\"flds\": [{\"name\": \"Back\", \"ord\": 1}, {\"name\": \"Front\", \"ord\": 0}]}}',"
                    + "'{\"1\": {\"name\": \"Default\"}, \"5\": {\"name\": \"JLPT::N5 Vocab\"}}')");
            note(statement, 1, 7, "<b>食べる</b>[sound:taberu.mp3]", "to&nbsp;eat<br>to have a meal");
            note(statement, 2, 7, "<div>水</div><img src=\"water.jpg\">", "water");
            statement.execute("INSERT INTO cards VALUES (1, 1, 5), (2, 2, 5)");
        }
        Path apkg = zip("JLPT N5.apkg", "collection.anki21", Files.readAllBytes(database));

        AnkiDeck deck = AnkiDeck.read(apkg);

        assertEquals("JLPT - N5 Vocab", deck.name());
        assertEquals(List.of("Front", "Back"), deck.fieldNames());
        assertEquals(List.of(List.of("食べる", "to eat to have a meal"), List.of("水", "water")), deck.notes());
    }

    @Test
    void readsANewerCompressedDeckAndIgnoresTheUpdateAnkiPlaceholder() throws Exception {
        Path database = folder.resolve("new.db");
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + database);
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE notes (id INTEGER, mid INTEGER, flds TEXT)");
            statement.execute("CREATE TABLE cards (id INTEGER, nid INTEGER, did INTEGER)");
            statement.execute("CREATE TABLE fields (ntid INTEGER, ord INTEGER, name TEXT)");
            statement.execute("CREATE TABLE decks (id INTEGER, name TEXT)");
            statement.execute("INSERT INTO fields VALUES (3, 0, 'Expression'), (3, 1, 'Reading'), (3, 2, 'Meaning')");
            statement.execute("INSERT INTO decks VALUES (1, 'Default'), (9, 'Core words')");
            note(statement, 1, 3, "猫", "ねこ", "cat");
            statement.execute("INSERT INTO cards VALUES (1, 1, 9)");
        }
        Path compressed = folder.resolve("new.zst");
        try (OutputStream out = new ZstdOutputStream(Files.newOutputStream(compressed))) {
            out.write(Files.readAllBytes(database));
        }
        Path apkg = folder.resolve("core.apkg");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(apkg))) {
            zip.putNextEntry(new ZipEntry("collection.anki2"));
            zip.write("an old-format collection that only says to update Anki".getBytes());
            zip.putNextEntry(new ZipEntry("collection.anki21b"));
            zip.write(Files.readAllBytes(compressed));
        }

        AnkiDeck deck = AnkiDeck.read(apkg);

        assertEquals("Core words", deck.name());
        assertEquals(List.of("Expression", "Reading", "Meaning"), deck.fieldNames());
        assertEquals(List.of(List.of("猫", "ねこ", "cat")), deck.notes());
    }

    @Test
    void aFileThatIsNotAnAnkiDeckSaysSo() throws IOException {
        Path notAZip = folder.resolve("words.apkg");
        Files.writeString(notAZip, "word,meaning");
        Path emptyZip = zip("empty.apkg", "media", "{}".getBytes());

        assertThrows(IOException.class, () -> AnkiDeck.read(notAZip));
        IOException noCollection = assertThrows(IOException.class, () -> AnkiDeck.read(emptyZip));
        assertTrue(noCollection.getMessage().contains("isn't an Anki deck"));
    }

    @Test
    void plainTextDropsFormattingFuriganaAndSounds() {
        assertEquals("日本語", AnkiDeck.plainText("<ruby>日本語<rt>にほんご</rt></ruby>"));
        assertEquals("日本語を勉強する", AnkiDeck.plainText(" 日本語[にほんご]を 勉強[べんきょう]する"));
        assertEquals("rock & roll", AnkiDeck.plainText("rock &amp; roll [sound:a.mp3]"));
        assertEquals("[n] noun", AnkiDeck.plainText("[n] noun"));
    }

    @Test
    void guessesColumnsFromCommonFieldNames() {
        assertEquals(List.of(ImportColumn.WORD, ImportColumn.READING, ImportColumn.MEANING, ImportColumn.SKIP,
                        ImportColumn.EXAMPLE),
                AnkiDeck.guessColumns(List.of(
                        "Vocabulary-Kanji", "Vocabulary-Furigana", "Vocabulary-English", "Vocabulary-Audio",
                        "Expression-Sentence")));
        // A plain kana field is a better reading than a furigana one.
        assertEquals(List.of(ImportColumn.WORD, ImportColumn.SKIP, ImportColumn.READING, ImportColumn.MEANING),
                AnkiDeck.guessColumns(List.of("Vocabulary-Kanji", "Vocabulary-Furigana", "Vocabulary-Kana", "Vocabulary-English")));
        assertEquals(List.of(ImportColumn.WORD, ImportColumn.MEANING), AnkiDeck.guessColumns(List.of("Front", "Back")));
        // Japanese Core 2000: the Expression and Reading fields are its example sentence.
        List<String> core2000 = List.of("Optimized-Voc-Index", "Vocabulary-Kanji", "Vocabulary-Furigana",
                "Vocabulary-Kana", "Vocabulary-English", "Vocabulary-Audio", "Vocabulary-Pos", "Caution",
                "Expression", "Reading", "Sentence-Kana", "Sentence-English");
        List<ImportColumn> guess = AnkiDeck.guessColumns(core2000);
        assertEquals(ImportColumn.WORD, guess.get(1));
        assertEquals(ImportColumn.READING, guess.get(3));
        assertEquals(ImportColumn.MEANING, guess.get(4));
        assertEquals(ImportColumn.EXAMPLE, guess.get(10));
        // Unfamiliar names: the first fields become the word and meaning, which the user can change.
        assertEquals(List.of(ImportColumn.WORD, ImportColumn.MEANING, ImportColumn.SKIP),
                AnkiDeck.guessColumns(List.of("A", "B", "C")));
    }

    @Test
    void importingMakesTheDeckAndWordsYouAlreadyHaveJoinItInsteadOfBeingCopied() {
        WordBank wordBank = new WordBank(new CardStore(folder.resolve("cards.json")));
        Deck mine = wordBank.createDeck("My words");
        wordBank.addCards(List.of(new Card("水", "みず", "water", "").withDeck(mine, true)));
        Deck anki = Deck.named("JLPT N5");

        WordBank.DeckAddResult result = wordBank.addAsDeck(anki, List.of(
                new Card("水", "みず", "water", "").withDeck(anki, true),
                new Card("猫", "ねこ", "cat", "").withDeck(anki, true)));

        assertEquals(1, result.newWords());
        assertEquals(1, result.alreadyHad());
        assertEquals(List.of(mine, anki), wordBank.decks());
        assertEquals(2, wordBank.cards().size());
        assertEquals(2, wordBank.countWordsIn(anki));
        assertTrue(wordBank.cards().stream().allMatch(card -> card.label() == MasteryLabel.NEW));
    }

    private static void note(Statement statement, long id, long noteType, String... fields) throws SQLException {
        statement.execute("INSERT INTO notes VALUES (" + id + ", " + noteType + ", '"
                + String.join(SEPARATOR, fields).replace("'", "''") + "')");
    }

    private Path zip(String fileName, String entryName, byte[] content) throws IOException {
        Path file = folder.resolve(fileName);
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file))) {
            zip.putNextEntry(new ZipEntry(entryName));
            zip.write(content);
        }
        return file;
    }
}
