package com.matt.flashcards;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a pasted word list into rows for the import preview: tab-separated text (copied from a
 * spreadsheet, or Quizlet's and Anki's text exports) as it is, and anything else one word per
 * line, written the usual ways: "食べる たべる to eat", "食べる (たべる) - to eat",
 * "食べる【たべる】to eat", "食べる, to eat", or the meaning first, "to eat - 食べる".
 */
final class PastedWords {

    private static final String JAPANESE = "[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}ー々〆〜]+";
    private static final String KANA = "[\\p{IsHiragana}\\p{IsKatakana}ー]+";
    private static final String OPEN = "[(（【\\[]";
    private static final String CLOSE = "[)）】\\]]";
    /** What people put between the Japanese and the meaning: a dash, colon, equals sign, or comma. */
    private static final String SEPARATOR = "[-–—:：=,、・]";

    /** "食べる (たべる) - to eat", "食べる たべる to eat", "食べる, to eat", "ありがとう thank you". */
    // The space before a reading belongs to the reading's part, so it isn't used up first and the
    // reading skipped (which put "たべる to eat" in the meaning).
    private static final Pattern JAPANESE_FIRST = Pattern.compile("^(" + JAPANESE + ")"
            + "(?:\\s*" + OPEN + "\\s*(" + KANA + ")\\s*" + CLOSE + "|\\s+(" + KANA + ")(?=\\s|" + SEPARATOR + "|$))?"
            + "\\s*" + SEPARATOR + "?\\s*(.*)$");

    /** "to eat - 食べる (たべる)", "to eat: 食べる". */
    private static final Pattern MEANING_FIRST = Pattern.compile("^([^\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}]*"
            + "\\p{IsLatin}[^\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}]*?)\\s*" + SEPARATOR + "?\\s*"
            + "(" + JAPANESE + ")\\s*(?:" + OPEN + "?\\s*(" + KANA + ")\\s*" + CLOSE + "?)?\\s*$");

    private PastedWords() {
    }

    /**
     * The rows in {@code text}: each tab-separated line's cells if any line has a tab, otherwise
     * a word, reading, and meaning from each line. Blank lines are left out; a line that can't be
     * read keeps its whole text as the word, so the preview shows it and skips it for having no
     * meaning.
     */
    static List<List<String>> read(String text) {
        List<String> lines = text.lines().map(String::strip).filter(line -> !line.isEmpty()).toList();
        boolean tabSeparated = lines.stream().anyMatch(line -> line.contains("\t"));
        List<List<String>> rows = new ArrayList<>();
        for (String line : lines) {
            rows.add(tabSeparated ? List.of(line.split("\t", -1)).stream().map(String::strip).toList()
                    : wordReadingMeaning(line));
        }
        return rows;
    }

    /** One line written by hand: its word, reading (or ""), and meaning (or ""). */
    static List<String> wordReadingMeaning(String pastedLine) {
        // Japanese text often uses the wide space (　) between the parts.
        String line = pastedLine.replace('　', ' ').strip();
        Matcher japaneseFirst = JAPANESE_FIRST.matcher(line);
        if (japaneseFirst.matches()) {
            String reading = japaneseFirst.group(2) != null ? japaneseFirst.group(2)
                    : japaneseFirst.group(3) != null ? japaneseFirst.group(3) : "";
            return List.of(japaneseFirst.group(1), reading, japaneseFirst.group(4).strip());
        }
        Matcher meaningFirst = MEANING_FIRST.matcher(line);
        if (meaningFirst.matches()) {
            String reading = meaningFirst.group(3) == null ? "" : meaningFirst.group(3);
            return List.of(meaningFirst.group(2), reading, meaningFirst.group(1).strip());
        }
        return List.of(line, "", "");
    }
}
