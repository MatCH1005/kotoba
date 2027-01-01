package com.matt.flashcards;

import java.io.IOException;
import java.util.List;
import javafx.geometry.HPos;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * The "Kana" page: charts of hiragana, katakana, and the combined sounds (きゃ, ファ…), in the
 * usual a i u e o order. Each tile shows the kana and its romaji; clicking it reads it aloud.
 */
class KanaPane extends VBox {

    private final JapaneseSpeaker speaker;
    private final VBox chart = new VBox(18);
    private final ScrollPane scroller = new ScrollPane(chart);
    /** Shows the chart chosen now: hiragana, katakana, or combinations. */
    private Runnable shownChart = () -> { };

    KanaPane(JapaneseSpeaker speaker) {
        this.speaker = speaker;

        Label intro = new Label();
        intro.textProperty().bind(Text.bind("kana.intro"));
        intro.getStyleClass().add("lesson-text");
        intro.setWrapText(true);
        intro.setMinHeight(Region.USE_PREF_SIZE);

        ToggleGroup charts = new ToggleGroup();
        ToggleButton hiragana = chartButton("kana.hiraganaChart", charts, this::showHiragana);
        ToggleButton katakana = chartButton("kana.katakanaChart", charts, this::showKatakana);
        ToggleButton combinations = chartButton("kana.combinationsChart", charts, this::showCombinations);
        HBox chartRow = new HBox(12, hiragana, katakana, combinations);

        chart.setPadding(new Insets(4, 16, 20, 0));
        scroller.setFitToWidth(true);
        scroller.getStyleClass().add("plain-scroll");
        VBox.setVgrow(scroller, Priority.ALWAYS);

        setSpacing(14);
        setPadding(new Insets(20));
        getChildren().addAll(PageTitle.of(NavMenu.Page.KANA, "deck-title"), intro, chartRow, scroller);
        hiragana.setSelected(true);
        showHiragana();
        // The charts' headings are made as a chart is shown, so show the chart again in a new language.
        Text.languageProperty().addListener((observable, oldLanguage, newLanguage) -> shownChart.run());
    }

    /** A button that shows a chart; {@code key} is its name in {@link Text}. */
    private static ToggleButton chartButton(String key, ToggleGroup group, Runnable show) {
        ToggleButton button = new ToggleButton();
        button.textProperty().bind(Text.bind(key));
        button.getStyleClass().add("mode-choice");
        button.setToggleGroup(group);
        button.setOnAction(event -> {
            // One chart is always showing: clicking the chosen one again keeps it.
            button.setSelected(true);
            show.run();
        });
        return button;
    }

    private void showHiragana() {
        shownChart = this::showHiragana;
        showSections(
                section("kana.basicHiragana", grid(KanaTable.VOWELS, KanaTable.basic())),
                section("kana.voiced", grid(KanaTable.VOWELS, KanaTable.voiced())));
    }

    private void showKatakana() {
        shownChart = this::showKatakana;
        showSections(
                section("kana.basicKatakana", grid(KanaTable.VOWELS, KanaTable.inKatakana(KanaTable.basic()))),
                section("kana.voiced",
                        grid(KanaTable.VOWELS, KanaTable.inKatakana(KanaTable.voiced()))));
    }

    private void showCombinations() {
        shownChart = this::showCombinations;
        Label how = new Label(Text.get("kana.howCombinations"));
        how.getStyleClass().add("lesson-text");
        how.setWrapText(true);
        FlowPane loanSounds = new FlowPane(8, 8);
        for (String kana : KanaTable.katakanaOnly()) {
            loanSounds.getChildren().add(tile(kana));
        }
        showSections(how,
                section("kana.hiragana", grid(KanaTable.COMBINATION_VOWELS, KanaTable.combinations())),
                section("kana.katakana", grid(KanaTable.COMBINATION_VOWELS, KanaTable.inKatakana(KanaTable.combinations()))),
                section("kana.loanSounds", loanSounds));
    }

    private void showSections(Node... sections) {
        chart.getChildren().setAll(sections);
        scroller.setVvalue(0);
    }

    /** A chart with a heading; {@code titleKey} is the heading in {@link Text}. */
    private static Node section(String titleKey, Node content) {
        Label heading = new Label(Text.get(titleKey));
        heading.getStyleClass().add("card-heading");
        return new VBox(8, heading, content);
    }

    /** A chart: vowels across the top, consonants down the side, and a tile for each kana. */
    private GridPane grid(List<String> columns, List<KanaTable.Row> rows) {
        GridPane grid = new GridPane();
        grid.setHgap(8);
        grid.setVgap(8);
        for (int column = 0; column < columns.size(); column++) {
            Label heading = new Label(columns.get(column));
            heading.getStyleClass().add("kana-heading");
            GridPane.setHalignment(heading, HPos.CENTER);
            grid.add(heading, column + 1, 0);
        }
        for (int row = 0; row < rows.size(); row++) {
            KanaTable.Row kanaRow = rows.get(row);
            Label consonant = new Label(kanaRow.consonant());
            consonant.getStyleClass().add("kana-heading");
            consonant.setMinWidth(28);
            grid.add(consonant, 0, row + 1);
            for (int column = 0; column < kanaRow.kana().size(); column++) {
                String kana = kanaRow.kana().get(column);
                if (!kana.isEmpty()) {
                    grid.add(tile(kana), column + 1, row + 1);
                }
            }
        }
        return grid;
    }

    /** One kana: the character, its romaji under it, and a click to hear it. */
    private Button tile(String kana) {
        Label character = new Label(kana);
        character.getStyleClass().add("kana-character");
        Label romaji = new Label(KanaTable.romaji(kana));
        romaji.getStyleClass().add("kana-romaji");
        VBox face = new VBox(0, character, romaji);
        face.setAlignment(Pos.CENTER);
        face.setMouseTransparent(true);
        Button tile = new Button();
        tile.setGraphic(face);
        tile.getStyleClass().add("kana-tile");
        tile.setTooltip(new Tooltip(Text.get("kana.hear", kana)));
        tile.setOnAction(event -> {
            try {
                speaker.speak(kana);
            } catch (IOException e) {
                tile.getTooltip().setText(Text.get("audio.failed"));
            }
        });
        return tile;
    }
}
