package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TextTest {

    @TempDir
    Path folder;

    @AfterEach
    void backToEnglish() {
        // Text is shared by the whole app, so leave it as the other tests expect it.
        Text.setLanguage(Language.ENGLISH);
    }

    private static Set<String> keys(String file) throws IOException {
        Properties properties = new Properties();
        try (InputStream in = TextTest.class.getResourceAsStream(file)) {
            properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        return new TreeSet<>(properties.stringPropertyNames());
    }

    @Test
    void everyEnglishTextHasATraditionalChineseOneAndNoMore() throws IOException {
        assertEquals(keys("messages.properties"), keys("messages_zh_TW.properties"));
    }

    @Test
    void switchingChangesTheTextAndSwitchingBackRestoresIt() {
        Text.setLanguage(Language.TRADITIONAL_CHINESE);
        assertEquals("設定", NavMenu.Page.SETTINGS.displayName());
        assertEquals("今天：12 / 20 題", DailyGoal.progressText(12, 20));
        assertEquals("待加強", MasteryLabel.STRUGGLING.displayName());

        Text.setLanguage(Language.ENGLISH);
        assertEquals("Settings", NavMenu.Page.SETTINGS.displayName());
        assertEquals("Today: 12 / 20 questions", DailyGoal.progressText(12, 20));
    }

    @Test
    void allWordsIsTranslatedButTheUsersOwnDecksKeepTheirNames() {
        Text.setLanguage(Language.TRADITIONAL_CHINESE);

        assertEquals("所有單字", DecksPane.ALL_WORDS.name());
        assertEquals("First deck", Deck.named("First deck").name());
    }

    @Test
    void decksMessagesAndMistakesAreExplainedInChinese() {
        Text.setLanguage(Language.TRADITIONAL_CHINESE);

        assertEquals("1 個新單字，另外 2 個你本來就有，也加進了這個牌組。", DecksPane.importSummary(1, 2));
        assertEquals("請選擇哪一欄是「意思」。",
                CsvImport.problemWith(List.of(ImportColumn.WORD, ImportColumn.READING)));
        IllegalArgumentException noMeaning =
                assertThrows(IllegalArgumentException.class, () -> new Card("猫", "ねこ", "", ""));
        assertEquals("請輸入單字的意思。", noMeaning.getMessage());
    }

    @Test
    void quizProgressAndChoicesAreNamedInChinese() {
        Text.setLanguage(Language.TRADITIONAL_CHINESE);

        assertEquals("Core 2000：已學會 3%，從 1% 上升", QuizPane.progressChange("Core 2000", 1, 3));
        assertEquals("最弱的單字優先", QuizSession.Order.WEAKEST_FIRST.toString());
        assertEquals("意思 → 日文", QuestionType.PICK_WORD.toString());
    }

    @Test
    void statsCardsAndImmersionMaterialsAreInChinese() throws IOException {
        Text.setLanguage(Language.TRADITIONAL_CHINESE);
        LocalDate wednesday = LocalDate.of(2026, 11, 4);
        PracticeLog log = new PracticeLog();
        log.recordAnswer(wednesday, true);

        List<StatsReport.StatCard> cards = StatsReport.cards(StatsReport.Period.WEEK, wednesday, log, List.of(),
                List.of(), 20, List.of(0, 0), 10, "n5-01");

        assertEquals("這週你回答了", cards.getFirst().caption());
        StatsReport.StatCard best = cards.get(2);
        assertEquals("11月4日", best.big());
        assertEquals("星期三", best.note());
        assertEquals("這週就到這裡", cards.getLast().caption());
        ImmersionGuide.Material nhk = ImmersionGuide.load().getFirst();
        assertEquals("用簡單日文改寫的真實新聞，附假名標音和語音。", nhk.shownDescription());
        assertEquals("3 天前", ImmersionGuide.age(wednesday.minusDays(3), wednesday));
    }

    @Test
    void everyHandPickedMaterialHasAChineseDescription() throws IOException {
        for (ImmersionGuide.Material material : ImmersionGuide.load()) {
            assertFalse(material.descriptionZh() == null || material.descriptionZh().isBlank(), material.name());
        }
    }

    @Test
    void translateShowsChineseLanguageNamesButStillAsksClaudeInEnglish() {
        Text.setLanguage(Language.TRADITIONAL_CHINESE);

        assertEquals("英文", TranslationDirection.ENGLISH_TO_JAPANESE.shownFromName());
        assertEquals("English", TranslationDirection.ENGLISH_TO_JAPANESE.fromName(), "what Claude is told");
        assertEquals("Anthropic 不接受你的 API 金鑰。請到設定檢查。", ClaudeTranslator.problem(401, "{}"));
    }

    @Test
    void textOnScreenFollowsTheLanguageAsSoonAsItChanges() {
        var title = Text.bind("page.home");
        assertEquals("Home", title.get());
        Text.setLanguage(Language.TRADITIONAL_CHINESE);
        assertEquals("首頁", title.get());
    }

    @Test
    void theChosenLanguageIsRememberedAfterARestart() {
        Path file = folder.resolve("settings.json");
        assertEquals(Language.ENGLISH, new AppSettings(file).language(), "English until one is chosen");

        new AppSettings(file).setLanguage(Language.TRADITIONAL_CHINESE);

        assertEquals(Language.TRADITIONAL_CHINESE, new AppSettings(file).language());
    }
}
