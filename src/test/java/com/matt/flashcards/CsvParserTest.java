package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CsvParserTest {

    @TempDir
    Path folder;

    @Test
    void splitsRowsAndCells() {
        assertEquals(
                List.of(List.of("食べる", "たべる", "to eat"), List.of("水", "みず", "water")),
                CsvParser.parse("食べる,たべる,to eat\n水,みず,water\n"));
    }

    @Test
    void quotedCellsCanContainCommasQuotesAndLineBreaks() {
        assertEquals(
                List.of(List.of("いい", "good, nice", "he said \"いい\"", "line one\nline two")),
                CsvParser.parse("いい,\"good, nice\",\"he said \"\"いい\"\"\",\"line one\nline two\""));
    }

    @Test
    void handlesWindowsLineEndingsBlankLinesAndEmptyCells() {
        assertEquals(
                List.of(List.of("猫", "", "cat"), List.of("犬", "いぬ", "dog")),
                CsvParser.parse("猫,,cat\r\n\r\n犬,いぬ,dog\r\n"));
    }

    @Test
    void ignoresTheByteOrderMarkExcelAddsToCsvUtf8Files() {
        assertEquals(List.of(List.of("word", "meaning")), CsvParser.parse("﻿word,meaning"));
    }

    @Test
    void readsUtf8Files() throws IOException {
        Path file = folder.resolve("words.csv");
        Files.writeString(file, "学校,がっこう,school", StandardCharsets.UTF_8);

        assertEquals(List.of(List.of("学校", "がっこう", "school")), CsvParser.readFile(file));
    }

    @Test
    void readsShiftJisFilesSavedByOlderJapaneseExcel() throws IOException {
        Path file = folder.resolve("words.csv");
        Files.write(file, "学校,がっこう,school".getBytes(Charset.forName("windows-31j")));

        assertEquals(List.of(List.of("学校", "がっこう", "school")), CsvParser.readFile(file));
    }
}
