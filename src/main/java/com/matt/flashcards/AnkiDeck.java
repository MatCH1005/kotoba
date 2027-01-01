package com.matt.flashcards;

import com.github.luben.zstd.ZstdInputStream;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

/**
 * The words in an Anki deck file (.apkg), as plain text: the deck's name, the names of its notes'
 * fields (such as Front, Back, Reading), and each note's field values.
 *
 * <p>An .apkg file is a zip holding an SQLite database. Anki 2.1.50 and later store it as
 * {@code collection.anki21b}, compressed with zstd, next to an old-format {@code collection.anki2}
 * that only says to update Anki; older versions store {@code collection.anki21} or
 * {@code collection.anki2}. Notes with different note types have different fields, so only the
 * note type most of the deck uses is read.
 *
 * @param notes each note's fields, in the same order as {@code fieldNames}
 */
record AnkiDeck(String name, List<String> fieldNames, List<List<String>> notes) {

    /** Anki separates a note's fields, and the parts of a deck name like "JLPT::N5", with this. */
    private static final String SEPARATOR = "\u001f";

    private static final Pattern SOUND = Pattern.compile("\\[sound:[^]]*]");
    private static final Pattern RUBY_TEXT = Pattern.compile("(?is)<rt>.*?</rt>|<rp>.*?</rp>");
    private static final Pattern LINE_BREAK = Pattern.compile("(?i)<br\\s*/?>|</?(div|p|li)[^>]*>");
    private static final Pattern TAG = Pattern.compile("<[^>]*>");
    /** Anki's furigana syntax, "漢字[かんじ]", shows the reading above the kanji. */
    private static final Pattern FURIGANA = Pattern.compile(" ?([\\p{IsHan}々]+)\\[[\\p{IsHiragana}\\p{IsKatakana}ー]+]");
    private static final Pattern ENTITY = Pattern.compile("&(#x[0-9a-fA-F]+|#[0-9]+|[a-zA-Z]+);");
    private static final Map<String, String> NAMED_ENTITIES = Map.of(
            "nbsp", " ", "amp", "&", "lt", "<", "gt", ">", "quot", "\"", "apos", "'");

    /**
     * Reads an Anki deck file.
     *
     * @throws IOException if the file can't be read or isn't an Anki deck
     */
    static AnkiDeck read(Path apkgFile) throws IOException {
        String fileName = apkgFile.getFileName().toString();
        String fallbackName = fileName.replaceFirst("(?i)\\.(apkg|colpkg)$", "");
        Path database = Files.createTempFile("anki-deck", ".db");
        try {
            try (ZipFile zip = new ZipFile(apkgFile.toFile())) {
                extractCollection(zip, database);
            } catch (ZipException e) {
                throw new IOException(Text.get("anki.notAnki"), e);
            }
            try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + database)) {
                return readCollection(connection, fallbackName);
            } catch (SQLException e) {
                throw new IOException(Text.get("anki.unreadable", e.getMessage()), e);
            }
        } finally {
            Files.deleteIfExists(database);
        }
    }

    /** Copies the newest-format collection in the zip to {@code database}, decompressing it if needed. */
    private static void extractCollection(ZipFile zip, Path database) throws IOException {
        ZipEntry compressed = zip.getEntry("collection.anki21b");
        if (compressed != null) {
            try (InputStream in = new ZstdInputStream(zip.getInputStream(compressed))) {
                Files.copy(in, database, StandardCopyOption.REPLACE_EXISTING);
            }
            return;
        }
        for (String name : List.of("collection.anki21", "collection.anki2")) {
            ZipEntry entry = zip.getEntry(name);
            if (entry != null) {
                try (InputStream in = zip.getInputStream(entry)) {
                    Files.copy(in, database, StandardCopyOption.REPLACE_EXISTING);
                }
                return;
            }
        }
        throw new IOException(Text.get("anki.noCollection"));
    }

    private static AnkiDeck readCollection(Connection connection, String fallbackName) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            // The note type most notes use; its notes are the ones imported.
            long noteType;
            try (ResultSet rows = statement.executeQuery(
                    "SELECT mid FROM notes GROUP BY mid ORDER BY count(*) DESC LIMIT 1")) {
                if (!rows.next()) {
                    return new AnkiDeck(fallbackName, List.of(), List.of());
                }
                noteType = rows.getLong(1);
            }
            boolean newFormat = hasTable(statement, "fields");
            List<String> fieldNames = newFormat ? fieldNamesFromTable(statement, noteType)
                    : fieldNamesFromJson(statement, noteType);

            List<List<String>> notes = new ArrayList<>();
            try (ResultSet rows = statement.executeQuery("SELECT flds FROM notes WHERE mid = " + noteType + " ORDER BY id")) {
                while (rows.next()) {
                    List<String> fields = new ArrayList<>();
                    for (String field : rows.getString(1).split(SEPARATOR, -1)) {
                        fields.add(plainText(field));
                    }
                    notes.add(fields);
                }
            }
            if (fieldNames.isEmpty() && !notes.isEmpty()) {
                for (int i = 1; i <= notes.getFirst().size(); i++) {
                    fieldNames.add(Text.get("anki.field", i));
                }
            }
            String name = deckName(statement, newFormat);
            return new AnkiDeck(name == null ? fallbackName : name, fieldNames, notes);
        }
    }

    private static boolean hasTable(Statement statement, String table) throws SQLException {
        try (ResultSet rows = statement.executeQuery(
                "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = '" + table + "'")) {
            return rows.next();
        }
    }

    private static List<String> fieldNamesFromTable(Statement statement, long noteType) throws SQLException {
        List<String> names = new ArrayList<>();
        try (ResultSet rows = statement.executeQuery(
                "SELECT name FROM fields WHERE ntid = " + noteType + " ORDER BY ord")) {
            while (rows.next()) {
                names.add(rows.getString(1));
            }
        }
        return names;
    }

    /** Older collections keep note types as JSON in the col table: {"id": {"flds": [{"name", "ord"}]}}. */
    private static List<String> fieldNamesFromJson(Statement statement, long noteType) throws SQLException {
        try (ResultSet rows = statement.executeQuery("SELECT models FROM col")) {
            if (!rows.next()) {
                return new ArrayList<>();
            }
            JsonObject model = JsonParser.parseString(rows.getString(1)).getAsJsonObject()
                    .getAsJsonObject(Long.toString(noteType));
            Map<Integer, String> byOrder = new TreeMap<>();
            if (model != null && model.has("flds")) {
                for (JsonElement field : model.getAsJsonArray("flds")) {
                    JsonObject fieldObject = field.getAsJsonObject();
                    byOrder.put(fieldObject.get("ord").getAsInt(), fieldObject.get("name").getAsString());
                }
            }
            return new ArrayList<>(byOrder.values());
        }
    }

    /** The name of the deck most cards are in, or null if it is Anki's empty "Default" deck. */
    private static String deckName(Statement statement, boolean newFormat) throws SQLException {
        long deckId;
        try (ResultSet rows = statement.executeQuery(
                "SELECT did FROM cards GROUP BY did ORDER BY count(*) DESC LIMIT 1")) {
            if (!rows.next()) {
                return null;
            }
            deckId = rows.getLong(1);
        }
        String name = null;
        if (newFormat && hasTable(statement, "decks")) {
            try (ResultSet rows = statement.executeQuery("SELECT name FROM decks WHERE id = " + deckId)) {
                name = rows.next() ? rows.getString(1) : null;
            }
        } else {
            try (ResultSet rows = statement.executeQuery("SELECT decks FROM col")) {
                if (rows.next()) {
                    JsonObject deck = JsonParser.parseString(rows.getString(1)).getAsJsonObject()
                            .getAsJsonObject(Long.toString(deckId));
                    name = deck == null ? null : deck.get("name").getAsString();
                }
            }
        }
        if (name == null || name.isBlank() || name.equals("Default")) {
            return null;
        }
        // A subdeck's name includes its parents: "JLPT::N5" (or with the separator in newer files).
        return String.join(" - ", name.replace(SEPARATOR, "::").split("::"));
    }

    /** A field's text without formatting, pictures, sounds, or furigana brackets. */
    static String plainText(String field) {
        String text = SOUND.matcher(field).replaceAll(" ");
        text = RUBY_TEXT.matcher(text).replaceAll("");
        text = LINE_BREAK.matcher(text).replaceAll(" ");
        text = TAG.matcher(text).replaceAll("");
        text = decodeEntities(text);
        text = FURIGANA.matcher(text).replaceAll("$1");
        return text.replaceAll("\\s+", " ").strip();
    }

    private static String decodeEntities(String text) {
        Matcher matcher = ENTITY.matcher(text);
        StringBuilder decoded = new StringBuilder();
        while (matcher.find()) {
            String entity = matcher.group(1);
            String replacement;
            if (entity.startsWith("#x") || entity.startsWith("#X")) {
                replacement = Character.toString(Integer.parseInt(entity.substring(2), 16));
            } else if (entity.startsWith("#")) {
                replacement = Character.toString(Integer.parseInt(entity.substring(1)));
            } else {
                replacement = NAMED_ENTITIES.getOrDefault(entity.toLowerCase(), matcher.group());
            }
            matcher.appendReplacement(decoded, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(decoded);
        return decoded.toString();
    }

    /**
     * Words in field names that hint at what a field holds, best hint first. A field matching an
     * earlier group is never a later one, so "Sentence-Kana" is an example, not a reading.
     */
    private static final Map<ImportColumn, List<String>> FIELD_NAME_CLUES = cluesInOrder();

    private static Map<ImportColumn, List<String>> cluesInOrder() {
        Map<ImportColumn, List<String>> clues = new LinkedHashMap<>();
        clues.put(ImportColumn.SKIP, List.of("audio", "sound", "image", "picture", "pos", "note", "tag", "frequency"));
        clues.put(ImportColumn.EXAMPLE, List.of("sentence", "example"));
        // Furigana fields look like "漢字[かんじ]", which becomes the kanji once cleaned up, so a
        // plain kana field is the better reading.
        clues.put(ImportColumn.READING, List.of("reading", "kana", "hiragana", "pronunciation", "読み", "furigana"));
        clues.put(ImportColumn.MEANING, List.of("meaning", "english", "definition", "translation", "gloss", "back", "意味"));
        clues.put(ImportColumn.WORD, List.of("vocab", "word", "kanji", "expression", "japanese", "term", "front", "単語"));
        return clues;
    }

    /**
     * A first guess at what each field holds, from its name: "Vocabulary-Kanji" or "Front" is the
     * word, "Reading" the reading, "Meaning" or "Back" the meaning, "Sentence" the example. Decks
     * often name related fields alike ("Vocabulary-Kanji", "Vocabulary-Kana"), so fields named
     * like the word's are preferred. If no field looks like the word or meaning, the first unused
     * fields are used.
     */
    static List<ImportColumn> guessColumns(List<String> fieldNames) {
        List<ImportColumn> kinds = new ArrayList<>();
        List<Integer> hints = new ArrayList<>();
        for (String fieldName : fieldNames) {
            String name = fieldName.toLowerCase();
            ImportColumn kind = ImportColumn.SKIP;
            int hint = -1;
            for (Map.Entry<ImportColumn, List<String>> clue : FIELD_NAME_CLUES.entrySet()) {
                hint = indexOfFirstMatch(clue.getValue(), name);
                if (hint >= 0) {
                    kind = clue.getKey();
                    break;
                }
            }
            kinds.add(kind);
            hints.add(hint);
        }

        List<ImportColumn> columns = new ArrayList<>(Collections.nCopies(fieldNames.size(), ImportColumn.SKIP));
        int word = bestField(kinds, hints, ImportColumn.WORD, fieldNames, "");
        String group = word < 0 ? "" : groupOf(fieldNames.get(word));
        if (word >= 0) {
            columns.set(word, ImportColumn.WORD);
        }
        for (ImportColumn column : List.of(ImportColumn.READING, ImportColumn.MEANING, ImportColumn.EXAMPLE)) {
            int field = bestField(kinds, hints, column, fieldNames, group);
            if (field >= 0) {
                columns.set(field, column);
            }
        }
        for (ImportColumn required : List.of(ImportColumn.WORD, ImportColumn.MEANING)) {
            if (!columns.contains(required)) {
                int free = columns.indexOf(ImportColumn.SKIP);
                if (free >= 0) {
                    columns.set(free, required);
                }
            }
        }
        return columns;
    }

    /** The field of this kind with the best hint, preferring fields in {@code group}; -1 if none. */
    private static int bestField(
            List<ImportColumn> kinds, List<Integer> hints, ImportColumn kind, List<String> fieldNames, String group) {
        int best = -1;
        int bestScore = Integer.MAX_VALUE;
        for (int i = 0; i < kinds.size(); i++) {
            if (kinds.get(i) != kind) {
                continue;
            }
            boolean inGroup = !group.isEmpty() && groupOf(fieldNames.get(i)).equals(group);
            int score = hints.get(i) + (inGroup ? 0 : 100);
            if (score < bestScore) {
                best = i;
                bestScore = score;
            }
        }
        return best;
    }

    /** The first part of a field name such as "Vocabulary-Kana" ("vocabulary"), or "" if it has one part. */
    private static String groupOf(String fieldName) {
        String[] parts = fieldName.toLowerCase().split("[-_ ]", 2);
        return parts.length == 2 ? parts[0] : "";
    }

    private static int indexOfFirstMatch(List<String> hints, String fieldName) {
        for (int i = 0; i < hints.size(); i++) {
            if (fieldName.contains(hints.get(i))) {
                return i;
            }
        }
        return -1;
    }
}
