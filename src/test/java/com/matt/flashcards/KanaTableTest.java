package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class KanaTableTest {

    private static List<String> allKana(List<KanaTable.Row> rows) {
        return rows.stream().flatMap(row -> row.kana().stream()).filter(kana -> !kana.isEmpty()).toList();
    }

    @Test
    void theBasicChartHasAll46KanaInFiveColumns() {
        assertEquals(46, allKana(KanaTable.basic()).size());
        assertTrue(KanaTable.basic().stream().allMatch(row -> row.kana().size() == 5), "every row lines up under a i u e o");
        assertEquals(25, allKana(KanaTable.voiced()).size());
    }

    @Test
    void tilesShowTheRightRomaji() {
        assertEquals("shi", KanaTable.romaji("し"));
        assertEquals("chi", KanaTable.romaji("ち"));
        assertEquals("tsu", KanaTable.romaji("つ"));
        assertEquals("fu", KanaTable.romaji("ふ"));
        assertEquals("o", KanaTable.romaji("を"));
        assertEquals("n", KanaTable.romaji("ん"));
        assertEquals("ja", KanaTable.romaji("じゃ"));
        assertEquals("kyo", KanaTable.romaji("きょ"));
        assertEquals("fa", KanaTable.romaji("ファ"));
        assertEquals("ti", KanaTable.romaji("ティ"));
        assertEquals("va", KanaTable.romaji("ヴァ"));
    }

    @Test
    void theKatakanaChartIsTheSameRowsInKatakana() {
        List<String> katakana = allKana(KanaTable.inKatakana(KanaTable.basic()));

        assertEquals(46, katakana.size());
        assertEquals("ア", katakana.getFirst());
        assertTrue(katakana.contains("ン"));
        assertTrue(katakana.contains("ヲ"));
    }

    @Test
    void combinationRowsAreNamedByTheirSound() {
        List<KanaTable.Row> combinations = KanaTable.combinations();

        assertEquals(List.of("きゃ", "きゅ", "きょ"), combinations.getFirst().kana());
        assertEquals("ky", combinations.getFirst().consonant());
        assertTrue(combinations.stream().anyMatch(row -> row.consonant().equals("sh")));
        assertTrue(combinations.stream().anyMatch(row -> row.consonant().equals("ch")));
    }
}
