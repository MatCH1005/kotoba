package com.matt.flashcards;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.stage.Popup;

/**
 * Typing Japanese without a Japanese keyboard: with a box's switch on あ or ア, romaji turns into
 * hiragana (neko → ねこ) or katakana (ge-mu → ゲーム) as it is typed. With it on A, typing is left
 * as it is, so the same box still takes English.
 */
final class KanaInput {

    private static final Map<String, String> SYLLABLES = new HashMap<>();

    static {
        String[] vowels = {"a", "i", "u", "e", "o"};
        String[][] rows = {
            {"", "あいうえお"}, {"k", "かきくけこ"}, {"g", "がぎぐげご"}, {"s", "さしすせそ"}, {"z", "ざじずぜぞ"},
            {"t", "たちつてと"}, {"d", "だぢづでど"}, {"n", "なにぬねの"}, {"h", "はひふへほ"}, {"b", "ばびぶべぼ"},
            {"p", "ぱぴぷぺぽ"}, {"m", "まみむめも"}, {"r", "らりるれろ"}, {"x", "ぁぃぅぇぉ"}, {"l", "ぁぃぅぇぉ"},
        };
        for (String[] row : rows) {
            for (int i = 0; i < 5; i++) {
                SYLLABLES.put(row[0] + vowels[i], String.valueOf(row[1].charAt(i)));
            }
        }
        String[][] extra = {
            {"ya", "や"}, {"yu", "ゆ"}, {"yo", "よ"}, {"wa", "わ"}, {"wo", "を"}, {"we", "うぇ"}, {"wi", "うぃ"},
            {"shi", "し"}, {"chi", "ち"}, {"tsu", "つ"}, {"fu", "ふ"}, {"ji", "じ"},
            {"xya", "ゃ"}, {"xyu", "ゅ"}, {"xyo", "ょ"}, {"lya", "ゃ"}, {"lyu", "ゅ"}, {"lyo", "ょ"},
            {"xtu", "っ"}, {"ltu", "っ"}, {"xtsu", "っ"}, {"xwa", "ゎ"},
            {"sha", "しゃ"}, {"shu", "しゅ"}, {"she", "しぇ"}, {"sho", "しょ"},
            {"cha", "ちゃ"}, {"chu", "ちゅ"}, {"che", "ちぇ"}, {"cho", "ちょ"},
            {"ja", "じゃ"}, {"ju", "じゅ"}, {"je", "じぇ"}, {"jo", "じょ"},
            {"fa", "ふぁ"}, {"fi", "ふぃ"}, {"fe", "ふぇ"}, {"fo", "ふぉ"},
            {"thi", "てぃ"}, {"dhi", "でぃ"}, {"dyu", "でゅ"}, {"vu", "ゔ"},
            {"-", "ー"}, {",", "、"}, {".", "。"},
        };
        for (String[] pair : extra) {
            SYLLABLES.put(pair[0], pair[1]);
        }
        // Old-style spellings people type too: si, ti, tu, hu, zi, di, du.
        SYLLABLES.put("si", "し");
        SYLLABLES.put("ti", "ち");
        SYLLABLES.put("tu", "つ");
        SYLLABLES.put("hu", "ふ");
        SYLLABLES.put("zi", "じ");
        SYLLABLES.put("di", "ぢ");
        SYLLABLES.put("du", "づ");
        // きゃ, きゅ, きょ and the rest: a consonant, y, and a, u, or o.
        String[][] yRows = {
            {"k", "き"}, {"g", "ぎ"}, {"n", "に"}, {"h", "ひ"}, {"b", "び"}, {"p", "ぴ"}, {"m", "み"}, {"r", "り"},
            {"s", "し"}, {"z", "じ"}, {"t", "ち"}, {"j", "じ"}, {"c", "ち"},
        };
        for (String[] row : yRows) {
            SYLLABLES.put(row[0] + "ya", row[1] + "ゃ");
            SYLLABLES.put(row[0] + "yu", row[1] + "ゅ");
            SYLLABLES.put(row[0] + "yo", row[1] + "ょ");
        }
    }

    private static final int LONGEST = 4;

    private KanaInput() {
    }

    /**
     * A whole word of romaji, such as "taberu" or "konnichiwa", in hiragana, or empty if it isn't
     * only romaji or doesn't all turn into kana (such as "xyz"). A final "n" is read as ん.
     */
    static Optional<String> romajiAsHiragana(String text) {
        String romaji = text.strip().toLowerCase(java.util.Locale.ROOT);
        if (romaji.isEmpty() || !romaji.matches("[a-z'-]+")) {
            return Optional.empty();
        }
        // Written romaji spells ん before a vowel as "nn" (konnichiha), where typing would read
        // "nn" as ん alone; "n'" is ん to the typing rules too.
        String hiragana = toHiragana(romaji.replaceAll("nn(?=[aiueoy])", "n'n"));
        if (hiragana.endsWith("n")) {
            hiragana = hiragana.substring(0, hiragana.length() - 1) + "ん";
        }
        return hiragana.chars().anyMatch(c -> c < 0x80) ? Optional.empty() : Optional.of(hiragana);
    }

    /**
     * {@code romaji} in hiragana, as far as it can be: letters that may still become a syllable
     * once more is typed (such as a final "k" or "n") are left as letters for now.
     */
    static String toHiragana(String romaji) {
        StringBuilder kana = new StringBuilder();
        String text = romaji.toLowerCase(java.util.Locale.ROOT);
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            char next = i + 1 < text.length() ? text.charAt(i + 1) : 0;
            if (c == 'n') {
                if (next == 0) {
                    // Could still be な, に, ... or ん; wait for the next letter.
                    kana.append(romaji, i, text.length());
                    break;
                }
                if (next == 'n' || next == '\'') {
                    kana.append('ん');
                    i += 2;
                    continue;
                }
                if ("aiueoy".indexOf(next) < 0) {
                    kana.append('ん');
                    i++;
                    continue;
                }
            }
            // A doubled consonant (kk, tt, ss) or "tch" is a small っ before the sound.
            if (isConsonant(c) && (next == c || (c == 't' && next == 'c'))) {
                kana.append('っ');
                i++;
                continue;
            }
            String match = null;
            for (int length = Math.min(LONGEST, text.length() - i); length >= 1; length--) {
                String candidate = SYLLABLES.get(text.substring(i, i + length));
                if (candidate != null) {
                    match = candidate;
                    i += length;
                    break;
                }
            }
            if (match != null) {
                kana.append(match);
                continue;
            }
            if (couldStillBecomeASyllable(text.substring(i))) {
                kana.append(romaji, i, text.length());
                break;
            }
            // Not romaji (a number, a space, a letter like q): keep it as typed.
            kana.append(romaji.charAt(i));
            i++;
        }
        return kana.toString();
    }

    private static boolean isConsonant(char c) {
        return c >= 'a' && c <= 'z' && "aiueon".indexOf(c) < 0;
    }

    private static boolean couldStillBecomeASyllable(String start) {
        if (start.length() >= LONGEST) {
            return false;
        }
        for (String romaji : SYLLABLES.keySet()) {
            if (romaji.length() > start.length() && romaji.startsWith(start)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Adds romaji typing to {@code field} and returns its switch, which starts on A (typing left
     * as it is). Clicking it or tapping Shift cycles A → あ (hiragana) → ア (katakana) → A.
     */
    static Button attach(TextInputControl field) {
        KanaMode.Switch modes = new KanaMode.Switch();
        Button kanaSwitch = new Button(KanaMode.LATIN.label());
        kanaSwitch.getStyleClass().add("kana-switch");
        Tooltip tooltip = new Tooltip();
        kanaSwitch.setTooltip(tooltip);
        Runnable showMode = () -> {
            KanaMode mode = modes.mode();
            kanaSwitch.setText(mode.label());
            kanaSwitch.getStyleClass().remove("kana-on");
            if (mode != KanaMode.LATIN) {
                kanaSwitch.getStyleClass().add("kana-on");
            }
            tooltip.textProperty().bind(Text.bind(switch (mode) {
                case LATIN -> "kanaInput.latin";
                case HIRAGANA -> "kanaInput.hiragana";
                case KATAKANA -> "kanaInput.katakana";
            }));
        };
        showMode.run();
        kanaSwitch.setOnAction(event -> {
            modes.cycle();
            showMode.run();
            field.requestFocus();
            field.end();
        });
        // Tapping Shift on its own while typing in the box moves to the next mode, like a click.
        ShiftTap shiftTap = new ShiftTap();
        field.addEventFilter(KeyEvent.KEY_PRESSED, event -> shiftTap.pressed(event.getCode()));
        field.addEventFilter(KeyEvent.KEY_RELEASED, event -> {
            if (shiftTap.released(event.getCode())) {
                modes.cycle();
                showMode.run();
            }
        });
        field.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> shiftTap.interrupted());
        addKanjiSuggestions(field, modes);
        UnaryOperator<TextFormatter.Change> romajiToKana = change -> {
            if (modes.mode() != KanaMode.LATIN && (change.isAdded() || change.isReplaced())) {
                convertBeforeCaret(change, modes.mode());
            }
            return change;
        };
        field.setTextFormatter(new TextFormatter<>(romajiToKana));
        return kanaSwitch;
    }

    /** The dictionary for kanji suggestions; set once at startup, and may still be loading. */
    private static CompletableFuture<JapaneseDictionary> dictionary = CompletableFuture.completedFuture(null);

    /** Lets every switch suggest kanji from {@code loading}, indexing it in the background. */
    static void useDictionary(CompletableFuture<JapaneseDictionary> loading) {
        dictionary = loading;
        loading.thenAcceptAsync(JapaneseDictionary::kanjiSuggestions);
    }

    private static KanjiSuggestions suggestions() {
        JapaneseDictionary loaded = dictionary.getNow(null);
        return loaded == null ? null : loaded.kanjiSuggestions();
    }

    /**
     * In あ mode, Space shows kanji for the kana just typed in a small list under the box, like a
     * Japanese keyboard: Space or ↓ moves down, ↑ moves up, Enter or a click picks one, and
     * Escape keeps the kana. With nothing to suggest, Space types a space as usual.
     */
    private static void addKanjiSuggestions(TextInputControl field, KanaMode.Switch modes) {
        ListView<KanjiSuggestions.Suggestion> list = new ListView<>();
        list.getStyleClass().addAll("word-list", "kanji-suggestions");
        list.setPrefWidth(380);
        list.setCellFactory(view -> new ListCell<>() {
            @Override
            protected void updateItem(KanjiSuggestions.Suggestion suggestion, boolean empty) {
                super.updateItem(suggestion, empty);
                if (empty || suggestion == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                Label kanji = new Label(suggestion.text());
                kanji.getStyleClass().add("suggestion-kanji");
                kanji.setMinWidth(Region.USE_PREF_SIZE);
                Label meaning = new Label(suggestion.meaning());
                meaning.getStyleClass().add("progress");
                HBox row = new HBox(12, kanji, meaning);
                row.setAlignment(Pos.CENTER_LEFT);
                setText(null);
                setGraphic(row);
            }
        });
        Popup popup = new Popup();
        popup.getContent().add(list);
        popup.setAutoHide(true);

        Runnable pick = () -> {
            KanjiSuggestions.Suggestion chosen = list.getSelectionModel().getSelectedItem();
            popup.hide();
            if (chosen != null) {
                int caret = field.getCaretPosition();
                field.replaceText(caret - chosen.replaces(), caret, chosen.text());
            }
        };
        list.setOnMouseClicked(event -> pick.run());

        // A key press the suggestions used (Space, Enter, ↓…) still types its character after it;
        // stop that too, or a space or new line ends up in the box (かんじ + space → か漢字).
        boolean[] keyWasUsed = new boolean[1];
        field.addEventFilter(KeyEvent.KEY_TYPED, event -> {
            if (keyWasUsed[0]) {
                keyWasUsed[0] = false;
                event.consume();
            }
        });
        // While the list is open, Windows may send keys to the list's own window rather than the
        // box, so the same keys are handled on both.
        Consumer<KeyEvent> listKeys = event -> {
            int selected = list.getSelectionModel().getSelectedIndex();
            int count = list.getItems().size();
            switch (event.getCode()) {
                case SPACE, DOWN -> list.getSelectionModel().select((selected + 1) % count);
                case UP -> list.getSelectionModel().select((selected - 1 + count) % count);
                case ENTER -> pick.run();
                case ESCAPE -> popup.hide();
                default -> {
                    // Typing on carries on with the kana as they are.
                    popup.hide();
                    return;
                }
            }
            list.scrollTo(list.getSelectionModel().getSelectedIndex());
            keyWasUsed[0] = true;
            event.consume();
        };
        list.addEventFilter(KeyEvent.KEY_PRESSED, listKeys::accept);
        list.addEventFilter(KeyEvent.KEY_TYPED, event -> {
            if (keyWasUsed[0]) {
                keyWasUsed[0] = false;
                event.consume();
            }
        });
        field.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            keyWasUsed[0] = false;
            if (popup.isShowing()) {
                listKeys.accept(event);
                return;
            }
            KanjiSuggestions kanji = suggestions();
            if (event.getCode() != KeyCode.SPACE || modes.mode() != KanaMode.HIRAGANA || kanji == null
                    || event.isShortcutDown()) {
                return;
            }
            int caret = field.getCaretPosition();
            // A last "n" is still waiting to become ん; it can't be anything else before a space.
            if (caret > 0 && field.getText().charAt(caret - 1) == 'n') {
                field.replaceText(caret - 1, caret, "ん");
            }
            List<KanjiSuggestions.Suggestion> found = kanji.forKana(field.getText(0, field.getCaretPosition()));
            if (found.isEmpty()) {
                return;
            }
            list.getItems().setAll(found);
            list.getSelectionModel().selectFirst();
            list.setPrefHeight(Math.min(found.size(), 6) * 44 + 4);
            Bounds box = field.localToScreen(field.getBoundsInLocal());
            popup.show(field, box.getMinX(), box.getMaxY() + 2);
            keyWasUsed[0] = true;
            event.consume();
        });
    }

    /** {@code hiragana} in katakana, such as げーむ → ゲーム; everything else is kept. */
    static String toKatakana(String hiragana) {
        StringBuilder katakana = new StringBuilder(hiragana.length());
        for (int i = 0; i < hiragana.length(); i++) {
            char c = hiragana.charAt(i);
            katakana.append(c >= 'ぁ' && c <= 'ゖ' ? (char) (c + 0x60) : c);
        }
        return katakana.toString();
    }

    /**
     * Converts what was just typed or pasted, together with the romaji right before it (the
     * start of a syllable typed a moment ago, such as the "k" before "o"), leaving the rest alone.
     */
    private static void convertBeforeCaret(TextFormatter.Change change, KanaMode mode) {
        String newText = change.getControlNewText();
        int end = change.getRangeStart() + change.getText().length();
        int start = change.getRangeStart();
        while (start > 0 && isRomaji(newText.charAt(start - 1))) {
            start--;
        }
        String typed = newText.substring(start, end);
        String hiragana = toHiragana(typed);
        String converted = mode == KanaMode.KATAKANA ? toKatakana(hiragana) : hiragana;
        if (converted.equals(typed)) {
            return;
        }
        int caret = change.getCaretPosition();
        int newCaret = caret >= end ? caret + converted.length() - typed.length() : start + converted.length();
        change.setRange(0, change.getControlText().length());
        change.setText(newText.substring(0, start) + converted + newText.substring(end));
        change.selectRange(newCaret, newCaret);
    }

    private static boolean isRomaji(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '\'' || c == '-' || c == ',' || c == '.';
    }
}
