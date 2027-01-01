package com.matt.flashcards;

import java.io.IOException;
import java.net.URL;
import java.net.http.HttpClient;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;

/**
 * The "Immersion" page: hand-picked free places to read, hear, watch, and sing real Japanese
 * ({@link ImmersionGuide}) and the newest videos and episodes from them ({@link ImmersionFeeds}), as
 * tiles that open in the browser, with dropdowns for the kind, the level, and new or hand-picked.
 */
class ImmersionPane extends VBox {

    private static final int COLUMNS = 2;
    /** How wide and tall each material's picture is. */
    private static final int THUMBNAIL_SIZE = 64;

    private final Consumer<String> openInBrowser;
    private final GridPane tiles = new GridPane();
    private final Label message = new Label();
    private List<ImmersionGuide.Material> materials = List.of();
    private ImmersionGuide.Type type;
    private ImmersionGuide.Level level;
    private ImmersionGuide.Show show = ImmersionGuide.Show.ALL;
    private final Label status = new Label();
    private final Label levelHint = new Label();
    /** What the status line says, kept so it can be said again in a new language. */
    private Supplier<String> statusText = () -> "";

    /** @param openInBrowser opens a web address in the user's browser */
    ImmersionPane(Consumer<String> openInBrowser) {
        this.openInBrowser = openInBrowser;

        Label intro = Text.label("immersion.intro");
        intro.getStyleClass().add("lesson-text");
        intro.setWrapText(true);
        intro.setMinHeight(Region.USE_PREF_SIZE);

        HBox choices = new HBox(10,
                dropdown("immersion.kind", ImmersionGuide.Type.values(), "immersion.allKinds", chosen -> type = chosen),
                dropdown("immersion.level", ImmersionGuide.Level.values(), "immersion.allLevels",
                        chosen -> level = chosen),
                dropdown("immersion.show", ImmersionGuide.Show.values(), null, chosen -> show = chosen),
                status);
        choices.setAlignment(Pos.CENTER_LEFT);
        status.getStyleClass().add("page-button-purpose");
        status.setWrapText(true);
        status.setMinWidth(0);
        HBox.setHgrow(status, Priority.ALWAYS);
        levelHint.textProperty().bind(Bindings.createStringBinding(ImmersionPane::levelHint, Text.languageProperty()));
        levelHint.getStyleClass().add("page-button-purpose");
        levelHint.setWrapText(true);

        tiles.setHgap(12);
        tiles.setVgap(12);
        for (int column = 0; column < COLUMNS; column++) {
            ColumnConstraints share = new ColumnConstraints();
            share.setPercentWidth(100.0 / COLUMNS);
            tiles.getColumnConstraints().add(share);
        }
        message.setWrapText(true);
        VBox list = new VBox(12, message, tiles);
        // Room on the right for the scroll bar, so it never covers the tiles.
        list.setPadding(new Insets(0, 16, 0, 0));
        ScrollPane scroller = new ScrollPane(list);
        scroller.setFitToWidth(true);
        scroller.getStyleClass().add("plain-scroll");
        VBox.setVgrow(scroller, Priority.ALWAYS);

        setSpacing(14);
        setPadding(new Insets(20));
        getChildren().addAll(PageTitle.of(NavMenu.Page.IMMERSION, "deck-title"), intro, choices, levelHint, scroller);

        try {
            materials = ImmersionGuide.load();
        } catch (IOException e) {
            message.setText(Text.get("immersion.reinstall", e.getMessage()));
            message.getStyleClass().add("error");
        }
        showTiles();
        checkForNewMaterials();
        // The tiles and the sources' status are written as they change, so write them again.
        Text.languageProperty().addListener((observable, oldLanguage, newLanguage) -> {
            status.setText(statusText.get());
            showTiles();
        });
    }

    /** "Beginner: for your first months  ·  Easy: …", what each level means. */
    private static String levelHint() {
        return String.join("  ·  ", Arrays.stream(ImmersionGuide.Level.values())
                .map(level -> Text.get("immersion.levelHintPart", level, level.meaning()))
                .toList());
    }

    /** Shows the sources' status, written again whenever the language changes. */
    private void showStatus(Supplier<String> text) {
        statusText = text;
        status.setText(text.get());
    }

    /** One choice in a dropdown: {@code value} is null for "all", named by {@code allKey}. */
    private record Choice<T>(String allKey, T value) {
        @Override
        public String toString() {
            return value == null ? Text.get(allKey) : value.toString();
        }
    }

    /**
     * A labelled dropdown of {@code values}, led by an "all" choice named {@code allName} unless it
     * is null. Picking one runs {@code onChosen} and shows the matching tiles.
     */
    private <T> HBox dropdown(String nameKey, T[] values, String allKey, Consumer<T> onChosen) {
        ComboBox<Choice<T>> picker = new ComboBox<>();
        Text.redrawOnSwitch(picker);
        if (allKey != null) {
            picker.getItems().add(new Choice<>(allKey, null));
        }
        for (T value : values) {
            picker.getItems().add(new Choice<>(null, value));
        }
        picker.getSelectionModel().selectFirst();
        picker.setOnAction(event -> {
            onChosen.accept(picker.getValue().value());
            showTiles();
        });
        Label label = Text.label(nameKey);
        label.setLabelFor(picker);
        label.setMinWidth(Region.USE_PREF_SIZE);
        HBox labelled = new HBox(6, label, picker);
        labelled.setAlignment(Pos.CENTER_LEFT);
        labelled.setMinWidth(Region.USE_PREF_SIZE);
        return labelled;
    }

    /**
     * Fetches the newest videos and episodes from the sources in the background, and adds them to
     * the tiles once they arrive. Without internet, only the hand-picked list shows.
     */
    private void checkForNewMaterials() {
        if (materials.isEmpty()) {
            return;
        }
        showStatus(() -> Text.get("immersion.checking"));
        HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
        ImmersionFeeds.fetchAll(http, materials).thenAccept(fetched -> Platform.runLater(() -> {
            if (fetched.sourcesFailed() == fetched.sourcesChecked()) {
                showStatus(() -> Text.get("immersion.unreachable"));
                return;
            }
            if (fetched.items().isEmpty()) {
                showStatus(() -> Text.get("immersion.nothingNew", ImmersionFeeds.NEW_FOR_MONTHS));
                return;
            }
            List<ImmersionGuide.Material> all = new ArrayList<>(materials);
            all.addAll(fetched.items());
            materials = List.copyOf(all);
            showStatus(() -> fetched.sourcesFailed() > 0
                    ? Text.get("immersion.newCountFailed", fetched.items().size(), fetched.sourcesFailed())
                    : Text.get("immersion.newCount", fetched.items().size()));
            showTiles();
        }));
    }

    private void showTiles() {
        tiles.getChildren().clear();
        if (materials.isEmpty()) {
            return;
        }
        List<ImmersionGuide.Material> shown = ImmersionGuide.filter(materials, type, level).stream()
                .filter(show::includes)
                .toList();
        message.setText(shown.isEmpty() ? Text.get("immersion.nothingHere") : "");
        message.setVisible(shown.isEmpty());
        message.setManaged(shown.isEmpty());
        for (int i = 0; i < shown.size(); i++) {
            tiles.add(tile(shown.get(i), openInBrowser, true), i % COLUMNS, i / COLUMNS);
        }
    }

    /**
     * One material: its picture (or, on Home, a square with the kind in Japanese, such as 読む), then
     * its name, kind and level, and what it is; clicking it opens the material. Home's "Immersion
     * for you" uses the same tiles without the pictures.
     */
    static HBox tile(ImmersionGuide.Material material, Consumer<String> openInBrowser, boolean withThumbnail) {
        URL thumbnail = withThumbnail ? ImmersionGuide.thumbnailOf(material) : null;
        Node square = thumbnail == null ? kindSquare(material) : thumbnail(thumbnail);
        Label name = new Label(material.name() + "  ↗");
        name.getStyleClass().add("quick-tile-name");
        Label kind = new Label(ImmersionGuide.kindAndLevel(material, LocalDate.now()));
        kind.getStyleClass().add("app-search-kind");
        Label about = new Label(material.shownDescription());
        about.getStyleClass().add("page-button-purpose");
        about.setWrapText(true);
        about.setMinHeight(Region.USE_PREF_SIZE);
        VBox text = new VBox(3, name, kind, about);
        HBox.setHgrow(text, Priority.ALWAYS);
        text.setMinWidth(0);
        // A plain row rather than a button: wrapped text inside a button makes it far too tall.
        HBox tile = new HBox(12, square, text);
        tile.setAlignment(Pos.TOP_LEFT);
        tile.getStyleClass().add("immersion-tile");
        tile.setMaxWidth(Double.MAX_VALUE);
        tile.setAccessibleRole(AccessibleRole.BUTTON);
        tile.setAccessibleText(Text.get("immersion.tileAccessible", material.name(), material.type(), material.level(),
                material.shownDescription()));
        tile.setFocusTraversable(true);
        tile.setOnMouseClicked(event -> openInBrowser.accept(material.url()));
        tile.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER || event.getCode() == KeyCode.SPACE) {
                openInBrowser.accept(material.url());
            }
        });
        return tile;
    }

    private static Label kindSquare(ImmersionGuide.Material material) {
        Label square = new Label(material.type().japanese());
        square.getStyleClass().add("quick-tile-square");
        square.setMinHeight(48);
        return square;
    }

    /**
     * The material's picture, square with rounded corners. A bundled picture is already square; one
     * from the internet loads in the background over a plain square, then is cropped to its middle.
     */
    private static Node thumbnail(URL picture) {
        ImageView view = new ImageView();
        view.setFitWidth(THUMBNAIL_SIZE);
        view.setFitHeight(THUMBNAIL_SIZE);
        view.setSmooth(true);
        Rectangle corners = new Rectangle(THUMBNAIL_SIZE, THUMBNAIL_SIZE);
        corners.setArcWidth(12);
        corners.setArcHeight(12);
        view.setClip(corners);
        if (!"https".equals(picture.getProtocol())) {
            view.setImage(new Image(picture.toExternalForm(), THUMBNAIL_SIZE * 2, THUMBNAIL_SIZE * 2, true, true));
            return view;
        }
        Image image = new Image(picture.toExternalForm(), true);
        image.progressProperty().addListener((observable, before, progress) -> {
            if (progress.doubleValue() >= 1 && !image.isError()) {
                view.setViewport(middleSquare(image, picture.getHost().endsWith("ytimg.com")));
                view.setImage(image);
            }
        });
        Region placeholder = new Region();
        placeholder.getStyleClass().add("quick-tile-square");
        StackPane holder = new StackPane(placeholder, view);
        holder.setMinSize(THUMBNAIL_SIZE, THUMBNAIL_SIZE);
        holder.setMaxSize(THUMBNAIL_SIZE, THUMBNAIL_SIZE);
        return holder;
    }

    /**
     * The largest square in the middle of {@code image}. YouTube's pictures are 4:3 with black bars
     * above and below the 16:9 video, so for them ({@code letterboxed}) the bars are left out.
     */
    private static Rectangle2D middleSquare(Image image, boolean letterboxed) {
        double width = image.getWidth();
        double height = letterboxed ? width * 9 / 16 : image.getHeight();
        double top = (image.getHeight() - height) / 2;
        double side = Math.min(width, height);
        return new Rectangle2D((width - side) / 2, top + (height - side) / 2, side, side);
    }
}
