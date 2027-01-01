package com.matt.flashcards;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Shown inside the Decks tab after picking a CSV file or an Anki deck: a preview of the first
 * rows, a dropdown above each column to say what it holds, and how many words will be imported or
 * skipped.
 */
class ImportPanel extends VBox {

    private static final int PREVIEW_ROWS = 5;

    private final Supplier<List<Card>> existingCards;
    private final Runnable onClose;

    private final Label title = new Label();
    private final CheckBox headerBox = new CheckBox();
    private final GridPane preview = new GridPane();
    private final Label summary = new Label();
    private final Button importButton = new Button();
    private final List<ComboBox<ImportColumn>> columnPickers = new ArrayList<>();

    private List<List<String>> rows = List.of();
    /** The Anki deck's field names, shown above the dropdowns; null for a CSV file. */
    private List<String> fieldNames;
    private Deck deck;
    private Consumer<List<Card>> onImport;
    private CsvImport.Plan plan;

    /**
     * @param existingCards the cards already saved, used to skip words the deck already has
     * @param onClose called to hide this panel, after importing or cancelling
     */
    ImportPanel(Supplier<List<Card>> existingCards, Runnable onClose) {
        this.existingCards = existingCards;
        this.onClose = onClose;

        title.getStyleClass().add("section-title");
        headerBox.textProperty().bind(Text.bind("import.headerRow"));
        Label instructions = Text.label("import.instructions");
        instructions.setWrapText(true);
        headerBox.setOnAction(event -> updatePreview());

        preview.setHgap(16);
        preview.setVgap(6);
        preview.getStyleClass().add("import-preview");

        importButton.getStyleClass().add("primary");
        importButton.setOnAction(event -> {
            onImport.accept(plan.cards());
            onClose.run();
        });
        Button cancelButton = new Button();
        cancelButton.textProperty().bind(Text.bind("common.cancel"));
        cancelButton.setOnAction(event -> onClose.run());

        // An Anki deck can have many fields, so the preview scrolls sideways instead of widening the page.
        ScrollPane previewScroll = new ScrollPane(preview);
        previewScroll.getStyleClass().add("plain-scroll");
        previewScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        // Tall enough for every preview row, so only sideways scrolling is ever needed.
        previewScroll.minViewportHeightProperty().bind(preview.heightProperty());
        previewScroll.prefViewportHeightProperty().bind(preview.heightProperty());

        setSpacing(12);
        getChildren().addAll(
                title, instructions, headerBox, previewScroll, summary, new HBox(12, importButton, cancelButton));
    }

    /**
     * Shows the preview for the rows of a CSV file, under the title {@code heading}.
     *
     * @param onImport called with the cards to add when the user confirms
     */
    void startCsv(String heading, List<List<String>> fileRows, Deck targetDeck, Consumer<List<Card>> onImport) {
        int columnCount = fileRows.stream().mapToInt(List::size).max().orElse(0);
        boolean hasHeader = CsvImport.looksLikeHeader(fileRows.getFirst());
        headerBox.setSelected(hasHeader);
        start(heading, fileRows, null, targetDeck, onImport,
                CsvImport.guessColumns(fileRows.getFirst(), columnCount, hasHeader));
    }

    /**
     * Shows the preview for an Anki deck's notes, with each field's name above its dropdown.
     *
     * @param heading what the preview says it imports, and into which deck
     * @param targetDeck the deck the words go into, which may not have been created yet
     * @param onImport called with the cards to add when the user confirms
     */
    void startAnki(AnkiDeck anki, String heading, Deck targetDeck, Consumer<List<Card>> onImport) {
        headerBox.setSelected(false);
        start(heading, anki.notes(), anki.fieldNames(), targetDeck, onImport,
                AnkiDeck.guessColumns(anki.fieldNames()));
    }

    private void start(String heading, List<List<String>> newRows, List<String> newFieldNames, Deck targetDeck,
            Consumer<List<Card>> importAction, List<ImportColumn> guesses) {
        rows = newRows;
        fieldNames = newFieldNames;
        deck = targetDeck;
        onImport = importAction;
        title.setText(heading);
        // An Anki deck's field names are known, so there is no header row to ask about.
        headerBox.setVisible(fieldNames == null);
        headerBox.setManaged(fieldNames == null);

        columnPickers.clear();
        for (ImportColumn guess : guesses) {
            ComboBox<ImportColumn> picker = new ComboBox<>();
            picker.getItems().setAll(ImportColumn.values());
            picker.setValue(guess);
            picker.setOnAction(event -> updatePreview());
            columnPickers.add(picker);
        }
        updatePreview();
        importButton.requestFocus();
    }

    private void updatePreview() {
        boolean hasHeader = fieldNames == null && headerBox.isSelected();
        preview.getChildren().clear();
        int firstDataRow = 1;
        if (fieldNames != null) {
            for (int column = 0; column < fieldNames.size(); column++) {
                Label fieldName = new Label(fieldNames.get(column));
                fieldName.getStyleClass().add("import-field-name");
                preview.add(fieldName, column, 0);
            }
            firstDataRow = 2;
        }
        for (int column = 0; column < columnPickers.size(); column++) {
            preview.add(columnPickers.get(column), column, firstDataRow - 1);
        }
        List<List<String>> dataRows = rows.subList(hasHeader ? 1 : 0, rows.size());
        for (int row = 0; row < Math.min(PREVIEW_ROWS, dataRows.size()); row++) {
            List<String> cells = dataRows.get(row);
            for (int column = 0; column < cells.size(); column++) {
                Label cell = new Label(cells.get(column));
                cell.setMaxWidth(220);
                preview.add(cell, column, firstDataRow + row);
            }
        }
        if (dataRows.size() > PREVIEW_ROWS) {
            Label more = new Label(Text.get("import.moreRows", dataRows.size() - PREVIEW_ROWS));
            more.getStyleClass().add("progress");
            preview.add(more, 0, firstDataRow + PREVIEW_ROWS, Math.max(1, columnPickers.size()), 1);
        }

        List<ImportColumn> columns = columnPickers.stream().map(ComboBox::getValue).toList();
        String problem = CsvImport.problemWith(columns);
        summary.getStyleClass().removeAll("error", "success");
        if (problem != null) {
            plan = null;
            summary.setText(problem);
            summary.getStyleClass().add("error");
            importButton.setText(Text.get("import.button"));
            importButton.setDisable(true);
            return;
        }
        plan = CsvImport.plan(rows, hasHeader, columns, deck, existingCards.get());
        summary.setText(describe(plan));
        int count = plan.cards().size();
        importButton.setText(Text.count("import.buttonCount", count));
        importButton.setDisable(count == 0);
    }

    private static String describe(CsvImport.Plan plan) {
        String text = Text.get("import.willImport", Text.count("count.words", plan.cards().size()));
        if (plan.missingWordOrMeaning() > 0) {
            text += " " + Text.get("import.skippedMissing", Text.count("count.rows", plan.missingWordOrMeaning()));
        }
        if (plan.duplicates() > 0) {
            text += " " + Text.get("import.skippedDuplicate", Text.count("count.rows", plan.duplicates()));
        }
        return text;
    }
}
