package com.matt.flashcards;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Works out which cards a CSV file would add to a deck, before anything is imported. */
final class CsvImport {

    /**
     * The cards an import would add, and how many rows it would skip.
     *
     * @param missingWordOrMeaning rows skipped because the word or meaning cell is empty
     * @param duplicates rows skipped because the deck (or an earlier row) already has that word
     */
    record Plan(List<Card> cards, int missingWordOrMeaning, int duplicates) {
    }

    private CsvImport() {
    }

    /** Whether the first row looks like column names, such as "word,reading,meaning". */
    static boolean looksLikeHeader(List<String> firstRow) {
        return firstRow.stream().anyMatch(cell -> ImportColumn.fromHeader(cell) != ImportColumn.SKIP);
    }

    /**
     * A first guess at what each column holds: from the header names if there is a header,
     * otherwise from the usual order word, reading, meaning, example.
     */
    static List<ImportColumn> guessColumns(List<String> firstRow, int columnCount, boolean hasHeader) {
        List<ImportColumn> columns = new ArrayList<>(Collections.nCopies(columnCount, ImportColumn.SKIP));
        if (hasHeader) {
            Set<ImportColumn> used = new HashSet<>();
            for (int i = 0; i < Math.min(columnCount, firstRow.size()); i++) {
                ImportColumn column = ImportColumn.fromHeader(firstRow.get(i));
                if (column != ImportColumn.SKIP && used.add(column)) {
                    columns.set(i, column);
                }
            }
            return columns;
        }
        List<ImportColumn> usualOrder = switch (columnCount) {
            case 1 -> List.of(ImportColumn.WORD);
            case 2 -> List.of(ImportColumn.WORD, ImportColumn.MEANING);
            case 3 -> List.of(ImportColumn.WORD, ImportColumn.READING, ImportColumn.MEANING);
            default -> List.of(
                    ImportColumn.WORD, ImportColumn.READING, ImportColumn.MEANING, ImportColumn.EXAMPLE);
        };
        for (int i = 0; i < Math.min(columnCount, usualOrder.size()); i++) {
            columns.set(i, usualOrder.get(i));
        }
        return columns;
    }

    /** A message explaining what is wrong with the column choices, or null if they are fine. */
    static String problemWith(List<ImportColumn> columns) {
        for (ImportColumn required : List.of(ImportColumn.WORD, ImportColumn.MEANING)) {
            long count = columns.stream().filter(column -> column == required).count();
            if (count == 0) {
                return Text.get("import.chooseColumn", required);
            }
            if (count > 1) {
                return Text.get("import.onlyOne", required);
            }
        }
        for (ImportColumn optional : List.of(ImportColumn.READING, ImportColumn.EXAMPLE)) {
            if (columns.stream().filter(column -> column == optional).count() > 1) {
                return Text.get("import.onlyOne", optional);
            }
        }
        return null;
    }

    /**
     * The cards that importing {@code rows} into {@code deck} would add. Rows missing a word or
     * meaning are skipped, as are words (with the same reading) the deck already has.
     */
    static Plan plan(
            List<List<String>> rows,
            boolean hasHeader,
            List<ImportColumn> columns,
            Deck deck,
            List<Card> existingCards) {
        Set<String> seen = new HashSet<>();
        for (Card card : existingCards) {
            if (card.isIn(deck)) {
                seen.add(duplicateKey(card));
            }
        }
        List<Card> cards = new ArrayList<>();
        int missing = 0;
        int duplicates = 0;
        for (List<String> row : rows.subList(hasHeader && !rows.isEmpty() ? 1 : 0, rows.size())) {
            Card card;
            try {
                card = new Card(
                        cell(row, columns, ImportColumn.WORD),
                        cell(row, columns, ImportColumn.READING),
                        cell(row, columns, ImportColumn.MEANING),
                        cell(row, columns, ImportColumn.EXAMPLE))
                        .withDeck(deck, true);
            } catch (IllegalArgumentException e) {
                missing++;
                continue;
            }
            if (seen.add(duplicateKey(card))) {
                cards.add(card);
            } else {
                duplicates++;
            }
        }
        return new Plan(cards, missing, duplicates);
    }

    private static String cell(List<String> row, List<ImportColumn> columns, ImportColumn wanted) {
        int index = columns.indexOf(wanted);
        return index >= 0 && index < row.size() ? row.get(index) : "";
    }

    private static String duplicateKey(Card card) {
        return card.word() + "\u0000" + card.reading();
    }
}
