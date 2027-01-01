package com.matt.flashcards;

import java.util.ArrayList;
import java.util.List;

/**
 * The kana charts for the Kana page, in the usual order: vowels a i u e o across, consonants
 * down. Rows are written in hiragana; the katakana charts are the same rows converted.
 */
final class KanaTable {

    /**
     * One row of a chart: its consonant (such as "k", or "" for the vowels) and its kana, with ""
     * for the gaps, such as やゆよ having no yi or ye.
     */
    record Row(String consonant, List<String> kana) {
    }

    /** Column headings for the five-vowel charts and for the combination charts. */
    static final List<String> VOWELS = List.of("a", "i", "u", "e", "o");
    static final List<String> COMBINATION_VOWELS = List.of("ya", "yu", "yo");

    private KanaTable() {
    }

    /** The 46 basic kana. */
    static List<Row> basic() {
        return List.of(
                row("", "あいうえお"), row("k", "かきくけこ"), row("s", "さしすせそ"), row("t", "たちつてと"),
                row("n", "なにぬねの"), row("h", "はひふへほ"), row("m", "まみむめも"), row("y", "や ゆ よ"),
                row("r", "らりるれろ"), row("w", "わ   を"), row("n", "ん    "));
    }

    /** Kana with ゛ (voiced) or ゜, such as が and ぱ. */
    static List<Row> voiced() {
        return List.of(row("g", "がぎぐげご"), row("z", "ざじずぜぞ"), row("d", "だぢづでど"),
                row("b", "ばびぶべぼ"), row("p", "ぱぴぷぺぽ"));
    }

    /** Kana with a small ゃ, ゅ, or ょ, which join into one sound: きゃ, しゅ, ちょ. */
    static List<Row> combinations() {
        List<Row> rows = new ArrayList<>();
        for (String start : List.of("き", "ぎ", "し", "じ", "ち", "に", "ひ", "び", "ぴ", "み", "り")) {
            List<String> kana = List.of(start + "ゃ", start + "ゅ", start + "ょ");
            rows.add(new Row(Romaji.of(start + "ゃ").replaceAll("a$", ""), kana));
        }
        return rows;
    }

    /** Sounds written only in katakana, for words from other languages, such as ファン and パーティー. */
    static List<String> katakanaOnly() {
        return List.of("ファ", "フィ", "フェ", "フォ", "ヴァ", "ヴィ", "ヴ", "ヴェ", "ヴォ", "ウィ", "ウェ", "ウォ",
                "ティ", "ディ", "シェ", "ジェ", "チェ");
    }

    /** {@code rows} written in katakana. */
    static List<Row> inKatakana(List<Row> rows) {
        return rows.stream()
                .map(row -> new Row(row.consonant(), row.kana().stream().map(KanaInput::toKatakana).toList()))
                .toList();
    }

    /** How a kana tile reads in romaji: し → shi, を → o. */
    static String romaji(String kana) {
        return Romaji.of(kana);
    }

    private static Row row(String consonant, String kana) {
        List<String> cells = new ArrayList<>();
        for (char c : kana.toCharArray()) {
            cells.add(c == ' ' ? "" : String.valueOf(c));
        }
        return new Row(consonant, cells);
    }
}
