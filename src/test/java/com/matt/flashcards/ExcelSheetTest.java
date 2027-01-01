package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ExcelSheetTest {

    @TempDir
    Path folder;

    /** Writes an .xlsx file made of {@code parts} (path inside the zip → its XML). */
    private Path workbook(Map<String, String> parts) throws IOException {
        Path file = folder.resolve("words.xlsx");
        try (OutputStream out = Files.newOutputStream(file); ZipOutputStream zip = new ZipOutputStream(out)) {
            for (Map.Entry<String, String> part : parts.entrySet()) {
                zip.putNextEntry(new ZipEntry(part.getKey()));
                zip.write(part.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return file;
    }

    /** A workbook whose only sheet is stored as {@code sheetFile}, the way Excel writes one. */
    private Path workbook(String sheetFile, String sheetRows, String sharedStrings) throws IOException {
        return workbook(Map.of(
                "xl/workbook.xml", """
                        <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                            xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                          <sheets><sheet name="Words" sheetId="1" r:id="rId1"/></sheets>
                        </workbook>""",
                "xl/_rels/workbook.xml.rels", """
                        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                          <Relationship Id="rId1" Target="worksheets/%s"
                              Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet"/>
                        </Relationships>""".formatted(sheetFile),
                "xl/sharedStrings.xml", "<sst>" + sharedStrings + "</sst>",
                "xl/worksheets/" + sheetFile, "<worksheet><sheetData>" + sheetRows + "</sheetData></worksheet>"));
    }

    @Test
    void readsEachCellIntoItsColumnFromTheSharedTexts() throws IOException {
        Path file = workbook("sheet1.xml", """
                <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c><c r="C1" t="s"><v>2</v></c></row>
                <row r="2"><c r="A2" t="s"><v>3</v></c><c r="B2" t="s"><v>4</v></c><c r="C2" t="s"><v>5</v></c></row>
                """, """
                <si><t>Word</t></si><si><t>Reading</t></si><si><t>Meaning</t></si>
                <si><t>食べる</t></si><si><t>たべる</t></si><si><r><t>to </t></r><r><t>eat</t></r></si>
                """);

        assertEquals(List.of(List.of("Word", "Reading", "Meaning"), List.of("食べる", "たべる", "to eat")),
                ExcelSheet.readFirstSheet(file));
    }

    @Test
    void anEmptyCellLeftOutOfTheFileKeepsTheOthersInTheirColumns() throws IOException {
        // 金魚 has no reading, so Excel writes only A1 and C1.
        Path file = workbook("sheet3.xml", """
                <row r="1"><c r="A1" t="inlineStr"><is><t>金魚</t></is></c><c r="C1" t="s"><v>0</v></c></row>
                <row r="2"><c r="A2" t="s"><v>1</v></c><c r="B2"><v>12</v></c></row>
                """, "<si><t>goldfish</t></si><si><t>月</t></si>");

        List<List<String>> rows = ExcelSheet.readFirstSheet(file);

        assertEquals(List.of("金魚", "", "goldfish"), rows.get(0));
        assertEquals(List.of("月", "12"), rows.get(1), "a number is read as its digits");
    }

    @Test
    void cellReferencesNameTheirColumn() {
        assertEquals(0, ExcelSheet.columnOf("A1"));
        assertEquals(2, ExcelSheet.columnOf("C4"));
        assertEquals(26, ExcelSheet.columnOf("AA7"));
    }

    @Test
    void aFileThatIsntAWorkbookSaysWhatToDo() throws IOException {
        Path oldExcel = folder.resolve("old.xlsx");
        Files.writeString(oldExcel, "not a zip");

        IOException problem = assertThrows(IOException.class, () -> ExcelSheet.readFirstSheet(oldExcel));
        assertTrue(problem.getMessage().contains(".xlsx"), problem.getMessage());
    }
}
