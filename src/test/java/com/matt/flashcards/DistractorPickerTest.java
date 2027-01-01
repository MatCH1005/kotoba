package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DistractorPickerTest {

    private static DictionaryEntry entry(String written, String reading, PartOfSpeech kind, String meaning) {
        return new DictionaryEntry(written, reading, kind, true, meaning);
    }

    /** A tiny dictionary where each kind of confusing word appears once among unrelated words. */
    private static final QuizDictionary DICTIONARY = new QuizDictionary(
            List.of(
                    entry("橋", "はし", PartOfSpeech.NOUN, "bridge"),
                    entry("箸", "はし", PartOfSpeech.NOUN, "chopsticks"),
                    entry("端", "はし", PartOfSpeech.NOUN, "end (e.g. of street)"),
                    entry("大", "だい", PartOfSpeech.NOUN, "big"),
                    entry("太い", "ふとい", PartOfSpeech.ADJECTIVE, "thick"),
                    entry("太", "た", PartOfSpeech.NOUN, "fat"),
                    entry("食べる", "たべる", PartOfSpeech.VERB, "to eat"),
                    entry("食う", "くう", PartOfSpeech.VERB, "to eat (rough speech)"),
                    entry("食事", "しょくじ", PartOfSpeech.NOUN, "meal"),
                    entry("飲む", "のむ", PartOfSpeech.VERB, "to drink"),
                    entry("空", "そら", PartOfSpeech.NOUN, "sky"),
                    entry("雲", "くも", PartOfSpeech.NOUN, "cloud"),
                    entry("走る", "はしる", PartOfSpeech.VERB, "to run")),
            Map.of("大", Set.of("大"), "太", Set.of("大", "丶"), "空", Set.of("穴", "工")));

    private final DistractorPicker picker = new DistractorPicker(DICTIONARY);

    private static List<String> meanings(List<QuizChoice> choices) {
        return choices.stream().map(QuizChoice::meaning).toList();
    }

    @Test
    void choicesCarryTheWordAndReadingForMeaningToJapaneseQuestions() {
        List<QuizChoice> choices = picker.pick(new Card("橋", "はし", "bridge", ""), List.of(), 2, new Random(1));

        assertTrue(choices.contains(new QuizChoice("箸", "はし", "chopsticks")));
        assertEquals("箸", QuestionType.PICK_WORD.choiceText(choices.get(choices.indexOf(
                new QuizChoice("箸", "はし", "chopsticks")))));
    }

    @Test
    void neverOffersAnotherWordThatAlsoMeansTheAnswer() {
        // 食う also means "to eat", so in a Meaning → Japanese question it would be a second right answer.
        List<QuizChoice> choices = picker.pick(new Card("食べる", "たべる", "to eat", ""), List.of(), 5, new Random(1));

        assertFalse(choices.stream().anyMatch(choice -> choice.word().equals("食う")));
    }

    @Test
    void wordsWithTheSameSoundComeFirst() {
        List<String> choices = meanings(picker.pick(new Card("橋", "はし", "bridge", ""), List.of(), 2, new Random(1)));

        assertEquals(Set.of("chopsticks", "end"), Set.copyOf(choices));
    }

    @Test
    void lookAlikeKanjiAreConfusingChoices() {
        List<String> choices = meanings(picker.pick(new Card("大", "だい", "big", ""), List.of(), 1, new Random(1)));

        assertEquals(List.of("fat"), choices);
    }

    @Test
    void wordsSharingAKanjiAreChosenButNotOnesMeaningTheSame() {
        List<String> choices = meanings(picker.pick(new Card("食べる", "たべる", "to eat", ""), List.of(), 3, new Random(1)));

        assertTrue(choices.contains("meal"));
        assertFalse(choices.contains("to eat"), "食う means the same thing, so it isn't a wrong choice");
        assertEquals(3, choices.size());
    }

    @Test
    void theUsersOwnRelatedWordsAreUsedToo() {
        List<Card> mine = List.of(new Card("空気", "くうき", "air", ""));

        List<String> choices = meanings(picker.pick(new Card("空", "そら", "sky", ""), mine, 1, new Random(1)));

        assertEquals(List.of("air"), choices);
    }

    @Test
    void unrelatedWordsOfTheUserAreNotUsedWhenADifferentKind() {
        List<Card> mine = List.of(new Card("泳ぐ", "およぐ", "to swim", ""));

        List<String> choices = meanings(picker.pick(new Card("雲", "くも", "cloud", ""), mine, 3, new Random(1)));

        assertFalse(choices.contains("to swim"), "a verb is an unrelated choice for a noun");
        assertEquals(3, choices.size());
    }

    @Test
    void alwaysFindsEnoughChoicesForAWordNotInTheDictionary() {
        List<String> choices = meanings(picker.pick(new Card("ぴよぴよ", "", "cheep cheep", ""), List.of(), 3, new Random(1)));

        assertEquals(3, choices.size());
        assertEquals(3, Set.copyOf(choices).size());
    }

    @Test
    void recognizesMeaningsThatAreBasicallyTheSameAnswer() {
        assertTrue(DistractorPicker.sameAnswer("to eat", "eat"));
        assertTrue(DistractorPicker.sameAnswer("cat (animal)", "cat"));
        assertTrue(DistractorPicker.sameAnswer("to eat", "eating until one is full"));
        assertFalse(DistractorPicker.sameAnswer("to eat", "to drink"));
        assertFalse(DistractorPicker.sameAnswer("bridge", "chopsticks"));
    }

    @Test
    void shortensLongMeaningsAndDropsNotesInParentheses() {
        assertEquals("water", DistractorPicker.shortMeaning("water (esp. cool or cold)"));
        assertEquals("(note only)", DistractorPicker.shortMeaning("(note only)"));
        assertTrue(DistractorPicker.shortMeaning(
                "a very long meaning that goes on and on well past the limit").endsWith("…"));
    }

    @Test
    void theBundledDictionaryGivesTheQuizOnlyCommonWordsAndFindsSameSoundWords() throws IOException {
        QuizDictionary bundled = JapaneseDictionary.load().forQuiz();

        // Only the ~22,600 common words, so wrong choices aren't obscure.
        assertTrue(bundled.size() > 20_000 && bundled.size() < 30_000, "size " + bundled.size());
        assertTrue(bundled.all().stream().allMatch(DictionaryEntry::common));
        List<String> choices = meanings(new DistractorPicker(bundled)
                .pick(new Card("橋", "はし", "bridge", ""), List.of(), 3, new Random(1)));
        // 箸 (chopsticks) and 端 (end) are also read はし; ties are broken randomly, so either may come.
        assertTrue(choices.contains("chopsticks") || choices.contains("end"),
                "expected a word that is also read はし: " + choices);
    }

    @Test
    void wordsThatSoundTheSameAreListedAsSoundAlikes() {
        DistractorPicker.Alikes alikes = picker.alikes("橋", "はし", "bridge", 6);

        assertEquals(List.of("箸", "端"), alikes.soundAlike().stream().map(QuizChoice::word).toList().subList(0, 2),
                "the same reading comes first");
        assertFalse(alikes.soundAlike().stream().anyMatch(choice -> choice.word().equals("橋")), "not the word itself");
    }

    @Test
    void aLookAlikeKanjiIsListedAsALookAlike() {
        DistractorPicker.Alikes alikes = picker.alikes("大", "だい", "big", 6);

        assertTrue(alikes.lookAlike().stream().anyMatch(choice -> choice.word().equals("太")), alikes.toString());
    }

    @Test
    void onlyWordsWithATrueSoundAlikeOrLookAlikeCount() {
        assertTrue(picker.hasTrueAlike(new Card("橋", "はし", "bridge", "")), "箸 and 端 are also はし");
        assertTrue(picker.hasTrueAlike(new Card("大", "だい", "big", "")), "太 looks like 大");
        assertFalse(picker.hasTrueAlike(new Card("飲む", "のむ", "to drink", "")));
        assertFalse(picker.hasTrueAlike(new Card("食事", "しょくじ", "meal", "")),
                "sharing a kanji with 食べる isn't enough");
    }

    @Test
    void eachWrongChoiceSaysWhyItIsAlike() {
        Card bridge = new Card("橋", "はし", "bridge", "");

        assertEquals("same sound", picker.likeness(bridge, new QuizChoice("箸", "はし", "chopsticks")));
        assertEquals("looks alike", picker.likeness(new Card("大", "だい", "big", ""), new QuizChoice("太", "た", "fat")));
        assertEquals("shares a kanji",
                picker.likeness(new Card("食べる", "たべる", "to eat", ""), new QuizChoice("食事", "しょくじ", "meal")));
        assertEquals("", picker.likeness(bridge, new QuizChoice("空", "そら", "sky")));
    }

    @Test
    void anUnrelatedWordNeverTakesTheScoreOfASoundAlikeWithASimilarMeaning() {
        // 帰る ("to go back") sounds like 変える; 行く ("to go") doesn't, but their meanings overlap, so
        // only one can be a choice. It must be 帰る, not 行く wearing 帰る's same-sound score.
        DistractorPicker kaeru = new DistractorPicker(new QuizDictionary(List.of(
                entry("帰る", "かえる", PartOfSpeech.VERB, "to go back"),
                entry("代える", "かえる", PartOfSpeech.VERB, "to substitute"),
                entry("飲む", "のむ", PartOfSpeech.VERB, "to drink")), Map.of()));
        List<Card> myWords = List.of(new Card("行く", "いく", "to go", ""));

        List<QuizChoice> choices = kaeru.pick(new Card("変える", "かえる", "to change", ""), myWords, 2, new Random(1));

        assertEquals(Set.of("帰る", "代える"), Set.copyOf(choices.stream().map(QuizChoice::word).toList()));
    }

    @Test
    void theSameWordWrittenInKanaIsNeverAWrongChoice() {
        // お巡りさん was offered "police officer · おまわりさん", a second right answer worded differently.
        DistractorPicker police = new DistractorPicker(new QuizDictionary(List.of(
                entry("おまわりさん", "おまわりさん", PartOfSpeech.NOUN, "police officer"),
                entry("巡る", "めぐる", PartOfSpeech.VERB, "to go around")), Map.of()));

        List<QuizChoice> choices = police.pick(new Card("お巡りさん", "おまわりさん", "policeman", ""), List.of(), 3,
                new Random(1));

        assertFalse(choices.stream().anyMatch(choice -> choice.word().equals("おまわりさん")), choices.toString());
    }
}
