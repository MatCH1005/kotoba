package com.matt.flashcards;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Splits a Japanese sentence into the dictionary's words, such as 今日は友達とラーメンを食べた →
 * 今日, 友達, ラーメン, 食べる. Japanese has no spaces, so it tries every way of cutting the
 * sentence into known words and keeps the one with the fewest, most common words. Conjugated
 * verbs and adjectives (食べた, 高くない) are turned back into their dictionary form, and the
 * sentence can be read out in hiragana (きょう は ともだち と ...). Particles
 * and other grammar words are left out of the list, since they aren't vocabulary to study.
 */
final class SentenceWords {

    /** One word found in the sentence: as it appeared there, and its dictionary entry. */
    record Found(String asWritten, DictionaryEntry entry) {
    }

    /** Grammar words that are skipped: particles, the copula, and common sentence endings. */
    private static final Set<String> GRAMMAR = Set.of(
            "は", "が", "を", "に", "で", "と", "も", "へ", "の", "や", "か", "ね", "よ", "な", "わ", "ぞ", "ぜ",
            "から", "まで", "より", "って", "けど", "けれど", "し", "ば", "だ", "です", "でした", "だった",
            "でしょう", "だろう", "じゃ", "では", "には", "とは", "のに", "ので", "かな", "よね", "かも");

    /** Longest piece of text tried as one word. */
    private static final int LONGEST_WORD = 12;

    /**
     * Endings of conjugated verbs and adjectives, and what each is in the dictionary form; for
     * example 食べた ends in "た", which an ichidan verb such as 食べる has in place of "る".
     * Endings are undone one at a time, so 食べませんでした → 食べます → 食べる.
     */
    private static final String[][] ENDINGS = {
        // Polite forms, back to ます, then ます back to the dictionary form.
        {"ませんでした", "ます"}, {"ました", "ます"}, {"ません", "ます"}, {"ましょう", "ます"}, {"まして", "ます"},
        {"ます", "る"}, {"います", "う"}, {"きます", "く"}, {"ぎます", "ぐ"}, {"します", "す"}, {"ちます", "つ"},
        {"にます", "ぬ"}, {"びます", "ぶ"}, {"みます", "む"}, {"ります", "る"},
        // "Want to": 食べたい → 食べます → 食べる.
        {"たい", "ます"}, {"たくない", "たい"}, {"たかった", "たい"},
        // Ongoing: 食べている → 食べて.
        {"ている", "て"}, {"ていた", "て"}, {"ています", "て"}, {"てる", "て"}, {"てた", "て"},
        {"でいる", "で"}, {"でいた", "で"}, {"でいます", "で"}, {"でる", "で"},
        // Past and て forms.
        // 行く is irregular (行った, 行って), and tried first: 行った almost always means "went", not 行う.
        {"った", "く"}, {"って", "く"},
        {"た", "る"}, {"った", "う"}, {"った", "つ"}, {"った", "る"}, {"いた", "く"}, {"いだ", "ぐ"},
        {"した", "す"}, {"んだ", "ぬ"}, {"んだ", "ぶ"}, {"んだ", "む"},
        {"て", "る"}, {"って", "う"}, {"って", "つ"}, {"って", "る"}, {"いて", "く"}, {"いで", "ぐ"},
        {"して", "す"}, {"んで", "ぬ"}, {"んで", "ぶ"}, {"んで", "む"},
        // Negative.
        {"ない", "る"}, {"わない", "う"}, {"かない", "く"}, {"がない", "ぐ"}, {"さない", "す"}, {"たない", "つ"},
        {"なない", "ぬ"}, {"ばない", "ぶ"}, {"まない", "む"}, {"らない", "る"}, {"なかった", "ない"},
        {"なくて", "ない"}, {"ないで", "ない"},
        // Let's / will: 食べよう, 行こう.
        {"よう", "る"}, {"おう", "う"}, {"こう", "く"}, {"ごう", "ぐ"}, {"そう", "す"}, {"とう", "つ"},
        {"ぼう", "ぶ"}, {"もう", "む"}, {"ろう", "る"},
        // If: 食べれば, 行けば.
        {"れば", "る"}, {"えば", "う"}, {"けば", "く"}, {"げば", "ぐ"}, {"せば", "す"}, {"てば", "つ"},
        {"べば", "ぶ"}, {"めば", "む"},
        // Can / is done: 食べられる.
        {"られる", "る"},
        // い-adjectives: 高かった, 高くない, 高くて, 高く, 高ければ, 高さ.
        {"かった", "い"}, {"くない", "い"}, {"くなかった", "い"}, {"くて", "い"}, {"く", "い"}, {"ければ", "い"},
        // する and 来る, which don't follow the patterns.
        {"した", "する"}, {"して", "する"}, {"しない", "する"}, {"します", "する"}, {"しよう", "する"},
        {"きた", "くる"}, {"きて", "くる"}, {"こない", "くる"}, {"きます", "くる"},
    };

    private final Map<String, List<DictionaryEntry>> byWritten = new HashMap<>();
    private final Map<String, List<DictionaryEntry>> byReading = new HashMap<>();

    /** Indexes {@code entries} for splitting; with the full dictionary this takes a moment. */
    SentenceWords(List<DictionaryEntry> entries) {
        for (DictionaryEntry entry : entries) {
            byWritten.computeIfAbsent(entry.written(), key -> new ArrayList<>()).add(entry);
            // Words written in kana in the sentence, such as ともだち for 友達; only everyday
            // words, so kana isn't matched to rare words that happen to sound the same.
            if (entry.common() && !entry.reading().equals(entry.written())) {
                byReading.computeIfAbsent(entry.reading(), key -> new ArrayList<>()).add(entry);
            }
        }
    }

    /** A possible word starting somewhere in the sentence. */
    private record Piece(int length, double cost, DictionaryEntry entry, boolean grammar) {
    }

    /** One piece of a split sentence: its text and what it was recognized as. */
    private record Part(String text, Piece piece) {
    }

    /**
     * How the sentence is read, in hiragana with a space between words, such as
     * "きょう は ともだち と らーめん を たべた".
     *
     * @param allFound false if some kanji weren't in the dictionary and are left as written
     */
    record Reading(String hiragana, boolean allFound) {
    }

    /** The vocabulary words in {@code japanese}, in order, each listed once. */
    List<Found> wordsIn(String japanese) {
        Map<String, Found> unique = new LinkedHashMap<>();
        for (Part part : split(japanese)) {
            DictionaryEntry entry = part.piece().entry();
            if (entry != null && !part.piece().grammar()) {
                // Each word once, in the order it first appears.
                unique.putIfAbsent(entry.written() + "\u0000" + entry.reading(), new Found(part.text(), entry));
            }
        }
        return List.copyOf(unique.values());
    }

    /**
     * How {@code japanese} is read. Dictionary words use their reading; conjugated words keep the
     * ending as written (食べた → たべた); kana stays as written, with katakana in hiragana; kanji
     * the dictionary doesn't know are left as written.
     */
    Reading readingOf(String japanese) {
        StringBuilder hiragana = new StringBuilder();
        boolean allFound = true;
        boolean lastWasUnknownKanji = false;
        for (Part part : split(japanese)) {
            Piece piece = part.piece();
            String text = part.text();
            char first = text.charAt(0);
            if (!TranslationDirection.isJapanese(first)) {
                // Punctuation sticks to the word before it; letters and numbers are their own word.
                if (Character.isWhitespace(first)) {
                    appendSpace(hiragana);
                } else if (first == '＿') {
                    // A quiz question's blank stands where a word goes, so it's spaced like one.
                    appendSpace(hiragana);
                    hiragana.append(first).append(' ');
                } else if (Character.isLetterOrDigit(first) && !endsWithLetterOrDigit(hiragana)) {
                    appendSpace(hiragana);
                    hiragana.append(first);
                } else {
                    hiragana.append(first);
                }
                lastWasUnknownKanji = false;
                continue;
            }
            String reading = readingOf(text, piece.entry());
            boolean unknownKanji = !Romaji.isAllKana(reading);
            allFound &= !unknownKanji;
            // Unknown kanji next to each other (such as a name) stay together as one word.
            if (!(unknownKanji && lastWasUnknownKanji)) {
                appendSpace(hiragana);
            }
            hiragana.append(Romaji.toHiragana(reading));
            lastWasUnknownKanji = unknownKanji;
        }
        return new Reading(hiragana.toString().strip(), allFound);
    }

    /** How the piece {@code text} is read, given the dictionary word it was recognized as (or null). */
    private static String readingOf(String text, DictionaryEntry entry) {
        if (entry == null || Romaji.isAllKana(text)) {
            return text;
        }
        if (text.equals(entry.written())) {
            return entry.reading();
        }
        // A conjugated form: the reading of the part shared with the dictionary form, then the
        // ending as written. 食べた shares 食べ with 食べる, read たべ, so it is たべ + た.
        String written = entry.written();
        int shared = 0;
        while (shared < text.length() && shared < written.length() && text.charAt(shared) == written.charAt(shared)) {
            shared++;
        }
        String writtenEnding = written.substring(shared);
        String textEnding = text.substring(shared);
        if (written.equals("来る")) {
            // 来る's own reading changes: 来ない is こない, 来た is きた, 来れば is くれば.
            char next = textEnding.isEmpty() ? 'る' : textEnding.charAt(0);
            String stem = "なよさら".indexOf(next) >= 0 ? "こ" : "れる".indexOf(next) >= 0 ? "く" : "き";
            return stem + textEnding;
        }
        if (shared == 0 || !entry.reading().endsWith(writtenEnding)) {
            return text;
        }
        return entry.reading().substring(0, entry.reading().length() - writtenEnding.length()) + textEnding;
    }

    private static void appendSpace(StringBuilder text) {
        if (!text.isEmpty() && text.charAt(text.length() - 1) != ' ') {
            text.append(' ');
        }
    }

    private static boolean endsWithLetterOrDigit(StringBuilder text) {
        return !text.isEmpty() && Character.isLetterOrDigit(text.charAt(text.length() - 1))
                && text.charAt(text.length() - 1) < '\u3000';
    }

    /**
     * Cuts {@code japanese} into pieces: tries every way of cutting it into known words and keeps
     * the cheapest, where common words cost less than rare ones and unknown characters cost most.
     */
    private List<Part> split(String japanese) {
        String text = japanese.strip();
        int n = text.length();
        // best[i] is the lowest cost of splitting the first i characters; how[i] the last piece.
        double[] best = new double[n + 1];
        Piece[] how = new Piece[n + 1];
        Arrays.fill(best, Double.MAX_VALUE);
        best[0] = 0;
        for (int start = 0; start < n; start++) {
            if (best[start] == Double.MAX_VALUE) {
                continue;
            }
            for (Piece piece : piecesAt(text, start)) {
                int end = start + piece.length();
                double cost = best[start] + piece.cost();
                if (cost < best[end]) {
                    best[end] = cost;
                    how[end] = piece;
                }
            }
        }
        Deque<Part> parts = new ArrayDeque<>();
        for (int end = n; end > 0; end -= how[end].length()) {
            parts.addFirst(new Part(text.substring(end - how[end].length(), end), how[end]));
        }
        return List.copyOf(parts);
    }

    /** Every way a word could start at {@code start}, with what each would cost. */
    private List<Piece> piecesAt(String text, int start) {
        List<Piece> pieces = new ArrayList<>();
        char first = text.charAt(start);
        if (!TranslationDirection.isJapanese(first)) {
            // Spaces, punctuation, letters, and numbers are passed over for free.
            pieces.add(new Piece(1, 0, null, false));
            return pieces;
        }
        // An unknown character is allowed, but costs more than any word, so words win.
        pieces.add(new Piece(1, 3.0, null, false));
        for (int length = 1; length <= LONGEST_WORD && start + length <= text.length(); length++) {
            String surface = text.substring(start, start + length);
            if (GRAMMAR.contains(surface)) {
                pieces.add(new Piece(length, 0.7, null, true));
            }
            DictionaryEntry direct = bestOf(byWritten.get(surface), null);
            if (direct != null) {
                pieces.add(new Piece(length, direct.common() ? 1.0 : 1.6, direct, false));
            }
            DictionaryEntry inKana = bestOf(byReading.get(surface), null);
            if (inKana != null && direct == null) {
                pieces.add(new Piece(length, 1.3, inKana, false));
            }
            DictionaryEntry conjugated = dictionaryFormOf(surface);
            if (conjugated != null) {
                pieces.add(new Piece(length, conjugated.common() ? 1.1 : 1.7, conjugated, false));
            }
        }
        return pieces;
    }

    /** The verb or adjective {@code surface} is a conjugated form of, or null if none. */
    private DictionaryEntry dictionaryFormOf(String surface) {
        for (String form : dictionaryForms(surface)) {
            DictionaryEntry entry = bestOf(byWritten.get(form), PartOfSpeech.VERB);
            if (entry == null) {
                entry = bestOf(byWritten.get(form), PartOfSpeech.ADJECTIVE);
            }
            if (entry == null) {
                entry = bestOf(byReading.get(form), PartOfSpeech.VERB);
            }
            if (entry != null) {
                return entry;
            }
        }
        return null;
    }

    /** What {@code surface} could be if its conjugation endings are undone, nearest first. */
    static List<String> dictionaryForms(String surface) {
        Set<String> forms = new LinkedHashSet<>();
        List<String> current = List.of(surface);
        for (int step = 0; step < 3 && !current.isEmpty(); step++) {
            List<String> next = new ArrayList<>();
            for (String word : current) {
                for (String[] ending : ENDINGS) {
                    // Keep at least one character before the ending, except for する and 来る.
                    boolean irregular = ending[1].equals("する") || ending[1].equals("くる");
                    if (word.endsWith(ending[0]) && (irregular || word.length() > ending[0].length())) {
                        String form = word.substring(0, word.length() - ending[0].length()) + ending[1];
                        if (forms.add(form)) {
                            next.add(form);
                        }
                    }
                }
            }
            current = next;
        }
        forms.remove(surface);
        return List.copyOf(forms);
    }

    /** The everyday entry of {@code candidates} (of the kind {@code kind}, if given), or null. */
    private static DictionaryEntry bestOf(List<DictionaryEntry> candidates, PartOfSpeech kind) {
        if (candidates == null) {
            return null;
        }
        DictionaryEntry best = null;
        for (DictionaryEntry entry : candidates) {
            if (kind != null && entry.partOfSpeech() != kind) {
                continue;
            }
            if (best == null || (entry.common() && !best.common())) {
                best = entry;
            }
        }
        return best;
    }
}
