package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GrammarLessonTest {

    private static GrammarGuide guide;
    private static List<GrammarLesson> lessons;

    @TempDir
    Path folder;

    @BeforeAll
    static void loadTheBundledGuide() throws IOException {
        guide = GrammarGuide.load();
        lessons = guide.allLessons();
    }

    @Test
    void n5HasTenLessonsWithDifferentIds() {
        GrammarGuide.Level n5 = guide.levels().getFirst();

        assertEquals("N5", n5.level());
        assertEquals(10, n5.lessons().size());
        assertEquals(lessons.size(), new HashSet<>(lessons.stream().map(GrammarLesson::id).toList()).size());
    }

    @Test
    void everyLessonHasEveryPart() {
        for (GrammarLesson lesson : lessons) {
            assertTrue(lesson.points().size() >= 3, lesson.id() + " lists what it covers");
            assertTrue(lesson.sections().size() >= 2, lesson.id() + " explains its points");
            for (GrammarLesson.Section section : lesson.sections()) {
                assertFalse(section.explanation().isEmpty(), lesson.id() + ": " + section.heading());
                assertFalse(section.examples().isEmpty(), lesson.id() + ": " + section.heading());
            }
            assertTrue(lesson.conversation().lines().size() >= 4, lesson.id() + " has a conversation");
            assertEquals(5, lesson.questions().size(), lesson.id());
            assertEquals(5, lesson.extraQuestions().size(), lesson.id() + " has 5 new questions for quizzes");
            assertEquals(2, lesson.writing().size(), lesson.id());
            assertFalse(lesson.links().isEmpty(), lesson.id() + " has a Learn more link");
        }
    }

    /** Every Japanese sentence in the guide with its reading: examples, conversations, and answers. */
    private static List<String[]> allSentences() {
        List<String[]> sentences = new ArrayList<>();
        for (GrammarLesson lesson : lessons) {
            for (GrammarLesson.Section section : lesson.sections()) {
                section.examples().forEach(example -> sentences.add(new String[] {example.japanese(), example.reading()}));
            }
            lesson.conversation().lines().forEach(line -> sentences.add(new String[] {line.japanese(), line.reading()}));
            lesson.writing().forEach(prompt -> sentences.add(new String[] {prompt.answer().japanese(), prompt.answer().reading()}));
        }
        return sentences;
    }

    @Test
    void everyReadingIsHiraganaThatRomajiCanRead() {
        for (String[] sentence : allSentences()) {
            String reading = sentence[1];
            for (char c : reading.toCharArray()) {
                boolean hiragana = c >= 'ぁ' && c <= 'ゖ';
                assertTrue(hiragana || " 。、ー？！".indexOf(c) >= 0, "'" + c + "' in the reading of " + sentence[0]);
            }
            // Romaji must come out as plain letters, so nothing was left unread.
            String romaji = Romaji.of(reading);
            assertTrue(romaji.matches("[a-z' .,?!]+"), romaji + " for " + sentence[0]);
        }
    }

    @Test
    void particlesAreReadAsSpokenInTheRomaji() {
        GrammarLesson first = lessons.getFirst();

        assertEquals("watashi wa gakusei desu.", first.sections().getFirst().examples().getFirst().romaji());
        assertEquals("nihon e ikimasu.", lessons.get(2).sections().get(1).examples().getFirst().romaji());
        assertEquals("shashin o totte mo ii desu ka.", lessons.get(6).sections().get(3).examples().getFirst().romaji());
        assertEquals("hai, gakusei desu. ken san wa?", first.conversation().lines().get(3).romaji());
    }

    @Test
    void everyQuestionHasFourDifferentChoicesAndAValidAnswer() {
        // The extra quiz questions are checked too, and must not repeat a lesson's Check questions.
        for (GrammarLesson lesson : lessons) {
            Set<String> checkPrompts = new HashSet<>(lesson.questions().stream().map(GrammarLesson.Question::prompt).toList());
            for (GrammarLesson.Question extra : lesson.extraQuestions()) {
                assertFalse(checkPrompts.contains(extra.prompt()), "repeats a Check question: " + extra.prompt());
            }
        }
        for (GrammarLesson lesson : lessons) {
            for (GrammarLesson.Question question : allQuestionsOf(lesson)) {
                assertEquals(4, question.choices().size(), question.prompt());
                assertEquals(4, new HashSet<>(question.choices()).size(), "choices repeat in " + question.prompt());
                assertTrue(question.answer() >= 0 && question.answer() < 4, question.prompt());
                assertFalse(question.explanation().isBlank(), question.prompt());
                // A fill-in-the-blank question needs its meaning, or the blank could be anything.
                if (question.prompt().contains("＿")) {
                    assertFalse(question.hint().isBlank(), question.prompt());
                }
            }
        }
    }

    @Test
    void everyLinkIsHttpsOnATrustedLearningSite() {
        List<String> urls = new ArrayList<>();
        lessons.forEach(lesson -> lesson.links().forEach(link -> urls.add(link.url())));
        guide.beyond().forEach(link -> urls.add(link.url()));
        guide.resources().forEach(resource -> urls.add(resource.url()));

        for (String url : urls) {
            assertTrue(GrammarGuide.isTrustedLink(url), url);
        }
        assertFalse(GrammarGuide.isTrustedLink("http://guidetojapanese.org/learn/grammar"), "plain http");
        assertFalse(GrammarGuide.isTrustedLink("https://example.com/japanese"), "an unknown site");
    }

    @Test
    void theLevelsBeyondTheAppAreLinked() {
        List<String> titles = guide.beyond().stream().map(GrammarGuide.Link::title).toList();

        assertTrue(titles.stream().anyMatch(title -> title.startsWith("N2")), titles.toString());
        assertTrue(titles.stream().anyMatch(title -> title.startsWith("N1")), titles.toString());
        assertTrue(guide.resources().size() >= 3);
    }

    @Test
    void finishedLessonsAreRememberedAfterARestart() throws IOException {
        Path file = folder.resolve("grammar.json");
        GrammarProgress progress = new GrammarProgress(file);
        progress.load();
        assertFalse(progress.isFinished(lessons.get(1)));

        assertTrue(progress.markFinished(lessons.get(1)));
        GrammarProgress afterRestart = new GrammarProgress(file);
        afterRestart.load();

        assertTrue(afterRestart.isFinished(lessons.get(1)));
        assertFalse(afterRestart.isFinished(lessons.getFirst()));
    }

    @Test
    void theRightAnswerIsNotAlwaysShownInTheSamePlace() {
        GrammarLesson.Question question = lessons.getFirst().questions().getFirst();
        Set<Integer> placesOfTheRightAnswer = new HashSet<>();
        for (int seed = 0; seed < 20; seed++) {
            List<Integer> order = question.shuffledOrder(new Random(seed));
            assertEquals(Set.of(0, 1, 2, 3), new HashSet<>(order), "every choice is shown once");
            placesOfTheRightAnswer.add(order.indexOf(question.answer()));
        }

        assertTrue(placesOfTheRightAnswer.size() > 1, "the right answer moves around");
    }

    @Test
    void n4HasTenLessonsAndEachSaysWhatItBuildsOn() {
        GrammarGuide.Level n4 = guide.levels().get(1);

        assertEquals("N4", n4.level());
        assertEquals(10, n4.lessons().size());
        for (GrammarLesson lesson : n4.lessons()) {
            assertFalse(lesson.buildsOn().isEmpty(), lesson.id() + " links back to earlier lessons");
        }
    }

    @Test
    void everyBuildsOnPointsToARealEarlierLesson() {
        List<String> ids = lessons.stream().map(GrammarLesson::id).toList();
        for (GrammarLesson lesson : lessons) {
            for (GrammarLesson.BuildsOn earlier : lesson.buildsOn()) {
                int earlierIndex = ids.indexOf(earlier.lesson());
                assertTrue(earlierIndex >= 0, lesson.id() + " builds on a missing lesson " + earlier.lesson());
                assertTrue(earlierIndex < ids.indexOf(lesson.id()), lesson.id() + " builds on a later lesson");
                assertFalse(earlier.note().isBlank(), lesson.id());
            }
        }
    }

    @Test
    void rightClickingAnySentenceOffersWordsToAdd() throws IOException {
        SentenceWords words = JapaneseDictionary.load().sentenceWords();
        for (String[] sentence : allSentences()) {
            assertFalse(words.wordsIn(sentence[0]).isEmpty(), "no words found in " + sentence[0]);
        }
        List<String> found = words.wordsIn("友達と映画を見ます。").stream().map(word -> word.entry().written()).toList();
        assertEquals(List.of("友達", "映画", "見る"), found);
    }

    private static List<GrammarLesson.Question> allQuestionsOf(GrammarLesson lesson) {
        List<GrammarLesson.Question> all = new ArrayList<>(lesson.questions());
        all.addAll(lesson.extraQuestions());
        return all;
    }
}
