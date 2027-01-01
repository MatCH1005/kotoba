package com.matt.flashcards;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

/**
 * Reads the first sheet of an Excel workbook (.xlsx) into rows of text, for the import preview.
 * An .xlsx file is a zip of XML files: the sheet holds each cell, and most text is kept once in a
 * shared list that cells point to by number. Only what an import needs is read: the text and
 * numbers in each cell, in their columns; formatting and formulas are left out.
 */
final class ExcelSheet {

    private ExcelSheet() {
    }

    /** The rows of the workbook's first sheet, each cell's text in its column ("" for empty cells). */
    static List<List<String>> readFirstSheet(Path file) throws IOException {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            List<String> shared = sharedStrings(zip);
            Document sheet = parse(zip, firstSheetPath(zip));
            List<List<String>> rows = new ArrayList<>();
            NodeList rowElements = sheet.getElementsByTagName("row");
            for (int i = 0; i < rowElements.getLength(); i++) {
                List<String> row = readRow((Element) rowElements.item(i), shared);
                if (row.stream().anyMatch(cell -> !cell.isBlank())) {
                    rows.add(row);
                }
            }
            return rows;
        } catch (ZipException e) {
            throw new IOException(Text.get("excel.notWorkbook"), e);
        }
    }

    private static List<String> readRow(Element row, List<String> shared) {
        List<String> cells = new ArrayList<>();
        NodeList cellElements = row.getElementsByTagName("c");
        for (int i = 0; i < cellElements.getLength(); i++) {
            Element cell = (Element) cellElements.item(i);
            // Empty cells are often left out of the file, so each cell goes in the column its
            // reference (such as C4) names.
            int column = cell.hasAttribute("r") ? columnOf(cell.getAttribute("r")) : cells.size();
            while (cells.size() < column) {
                cells.add("");
            }
            String text = cellText(cell, shared);
            if (column < cells.size()) {
                cells.set(column, text);
            } else {
                cells.add(text);
            }
        }
        return cells;
    }

    private static String cellText(Element cell, List<String> shared) {
        String type = cell.getAttribute("t");
        if (type.equals("inlineStr")) {
            return allText(cell, "t");
        }
        String value = allText(cell, "v");
        if (type.equals("s") && !value.isEmpty()) {
            int index = Integer.parseInt(value.strip());
            return index < shared.size() ? shared.get(index) : "";
        }
        return value.strip();
    }

    /** The column a cell reference names, counting from 0: A1 is 0, C4 is 2, AA7 is 26. */
    static int columnOf(String reference) {
        int column = 0;
        for (char letter : reference.toCharArray()) {
            if (!Character.isLetter(letter)) {
                break;
            }
            column = column * 26 + (Character.toUpperCase(letter) - 'A' + 1);
        }
        return column - 1;
    }

    /** The workbook's shared texts, in order; a piece of text with mixed formatting is joined back up. */
    private static List<String> sharedStrings(ZipFile zip) throws IOException {
        List<String> shared = new ArrayList<>();
        if (zip.getEntry("xl/sharedStrings.xml") == null) {
            return shared;
        }
        NodeList items = parse(zip, "xl/sharedStrings.xml").getElementsByTagName("si");
        for (int i = 0; i < items.getLength(); i++) {
            shared.add(allText((Element) items.item(i), "t"));
        }
        return shared;
    }

    /** Where the first sheet (the first tab in Excel) is stored, which isn't always sheet1.xml. */
    private static String firstSheetPath(ZipFile zip) throws IOException {
        Element firstSheet = (Element) parse(zip, "xl/workbook.xml").getElementsByTagName("sheet").item(0);
        if (firstSheet == null) {
            throw new IOException(Text.get("excel.noSheets"));
        }
        String id = firstSheet.getAttribute("r:id");
        NodeList links = parse(zip, "xl/_rels/workbook.xml.rels").getElementsByTagName("Relationship");
        for (int i = 0; i < links.getLength(); i++) {
            Element link = (Element) links.item(i);
            if (link.getAttribute("Id").equals(id)) {
                String target = link.getAttribute("Target");
                return target.startsWith("/") ? target.substring(1) : "xl/" + target;
            }
        }
        return "xl/worksheets/sheet1.xml";
    }

    private static String allText(Element parent, String tag) {
        StringBuilder text = new StringBuilder();
        NodeList parts = parent.getElementsByTagName(tag);
        for (int i = 0; i < parts.getLength(); i++) {
            text.append(parts.item(i).getTextContent());
        }
        return text.toString();
    }

    private static Document parse(ZipFile zip, String name) throws IOException {
        ZipEntry entry = zip.getEntry(name);
        if (entry == null) {
            throw new IOException(Text.get("excel.missing", name));
        }
        try (InputStream in = zip.getInputStream(entry)) {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            // A file from anywhere may not pull in other files or define its own entities.
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setExpandEntityReferences(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setErrorHandler(new DefaultHandler());
            return builder.parse(in);
        } catch (ParserConfigurationException | SAXException e) {
            throw new IOException(Text.get("excel.damaged"), e);
        }
    }
}
