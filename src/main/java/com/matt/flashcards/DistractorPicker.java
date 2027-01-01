package com.matt.flashcards;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Chooses wrong choices for a quiz question that are easy to confuse with the right one: words
 * that sound the same, use a look-alike kanji, share a kanji, sound almost the same, or are the
 * same kind of word. Words whose meaning is basically the right answer are never chosen, so a
 * question never has two right answers.
 */
final class DistractorPicker {

    // How strongly each kind of match makes a word a good confusing choice.
    static final double SAME_SOUND = 5;
    static final double LOOK_ALIKE_KANJI = 5;
    static final double LOOK_ALIKE_SINGLE_KANJI = 4;
    static final double SHARES_KANJI = 3;
    static final double ALMOST_SAME_SOUND = 2;
    static final double SAME_KIND_BONUS = 1;
    static final double SAME_KIND_ONLY = 0.5;

    /** How many words one kana apart {@link #alikes} lists after the ones that sound the same. */
    static final int MOST_ALMOST_SAME_SOUND = 2;

    /** Longest meaning shown on a choice button. */
    private static final int MAX_MEANING_LENGTH = 40;

    private static final String HIRAGANA =
            "あいうえおかきくけこがぎぐげごさしすせそざじずぜぞたちつてとだぢづでどなにぬねの"
                    + "はひふへほばびぶべぼぱぴぷぺぽまみむめもやゆよらりるれろわをんゃゅょっ";

    private final QuizDictionary dictionary;
    /** {@link #hasTrueAlike} for each word already checked (word|reading), as decks are checked often. */
    private final Map<String, Boolean> trueAlikeCache = new HashMap<>();

    DistractorPicker(QuizDictionary dictionary) {
        this.dictionary = dictionary;
    }

    /**
     * Picks up to {@code count} wrong choices for a question about {@code target}, best matches
     * first. The same choices suit both question types: one shows their meanings, the other their
     * words. The user's other words ({@code otherCards}) are considered alongside the dictionary.
     */
    List<QuizChoice> pick(Card target, List<Card> otherCards, int count, Random random) {
        Candidates candidates = new Candidates(target);
        String word = target.word();
        String reading = readingOf(target);
        PartOfSpeech kind = kindOf(target);

        // The user's own words count only when they are related or the same kind of word;
        // unrelated words would make random-looking choices.
        for (Card other : otherCards) {
            double score = relation(word, reading, other.word(), readingOf(other));
            boolean sameKind = kindOf(other) == kind;
            if (score > 0) {
                candidates.add(QuizChoice.of(other), score + (sameKind ? SAME_KIND_BONUS : 0));
            } else if (sameKind) {
                candidates.add(QuizChoice.of(other), SAME_KIND_ONLY);
            }
        }

        for (DictionaryEntry entry : relatedEntries(word, reading)) {
            double score = relation(word, reading, entry.written(), entry.reading());
            candidates.add(QuizChoice.of(entry),
                    score + (entry.partOfSpeech() == kind ? SAME_KIND_BONUS : 0));
        }

        // If nothing related was found, fall back to random words of the same kind, then any kind.
        if (candidates.size() < count) {
            addRandom(candidates, dictionary.withPartOfSpeech(kind), SAME_KIND_ONLY, random);
        }
        if (candidates.size() < count) {
            addRandom(candidates, dictionary.all(), 0.1, random);
        }
        return candidates.best(count, random);
    }

    /** How confusable two words are, by sound and by kanji; 0 if they are unrelated. */
    private double relation(String word, String reading, String otherWord, String otherReading) {
        return Math.max(soundScore(reading, otherReading), lookScore(word, otherWord));
    }

    /** How alike two readings sound: the same, one kana apart, or (0) not alike. */
    private static double soundScore(String reading, String otherReading) {
        if (reading.isEmpty()) {
            return 0;
        }
        if (reading.equals(otherReading)) {
            return SAME_SOUND;
        }
        return differsByOneKana(reading, otherReading) ? ALMOST_SAME_SOUND : 0;
    }

    /** How alike two words look: a look-alike kanji swapped in, a shared kanji, or (0) not alike. */
    private double lookScore(String word, String otherWord) {
        double score = 0;
        List<String> otherKanji = QuizDictionary.kanjiIn(otherWord);
        for (String character : QuizDictionary.kanjiIn(word)) {
            for (String lookAlike : dictionary.lookAlikes(character)) {
                if (otherWord.equals(word.replace(character, lookAlike))) {
                    score = Math.max(score, LOOK_ALIKE_KANJI);
                } else if (otherWord.equals(lookAlike)) {
                    score = Math.max(score, LOOK_ALIKE_SINGLE_KANJI);
                }
            }
            if (otherKanji.contains(character)) {
                score = Math.max(score, SHARES_KANJI);
            }
        }
        return score;
    }

    /** A word's sound-alikes and look-alikes, each closest first. */
    record Alikes(List<QuizChoice> soundAlike, List<QuizChoice> lookAlike) {

        boolean isEmpty() {
            return soundAlike.isEmpty() && lookAlike.isEmpty();
        }
    }

    /**
     * Common words that sound like {@code word} (the same reading, then one kana apart) and that
     * look like it (a look-alike kanji, then a shared kanji), at most {@code most} of each. Other
     * spellings of the same word, which mean the same as {@code meaning}, are left out.
     */
    Alikes alikes(String word, String reading, String meaning, int most) {
        Map<QuizChoice, Double> sound = new LinkedHashMap<>();
        Map<QuizChoice, Double> look = new LinkedHashMap<>();
        for (DictionaryEntry entry : relatedEntries(word, reading)) {
            if (isSameWord(word, reading, meaning, entry)) {
                continue;
            }
            QuizChoice choice = new QuizChoice(entry.written(), entry.reading(), shortMeaning(entry.firstMeaning()));
            double sounds = soundScore(reading, entry.reading());
            if (sounds > 0) {
                sound.merge(choice, sounds, Math::max);
            }
            double looks = lookScore(word, entry.written());
            if (looks > 0) {
                look.merge(choice, looks, Math::max);
            }
        }
        // Words one kana apart are many (はし: あし, いし, はち…), so only a couple follow the true sound-alikes.
        int almostSame = 0;
        Iterator<Double> soundScores = sound.values().iterator();
        while (soundScores.hasNext()) {
            if (soundScores.next() < SAME_SOUND && ++almostSame > MOST_ALMOST_SAME_SOUND) {
                soundScores.remove();
            }
        }
        return new Alikes(closest(sound, most), closest(look, most));
    }

    /**
     * Whether {@code card} has a true sound-alike (the same reading) or look-alike (a look-alike
     * kanji) among the common words; merely sharing a kanji or being one kana apart doesn't count,
     * since nearly every word has one of those.
     */
    boolean hasTrueAlike(Card card) {
        String reading = readingOf(card);
        return trueAlikeCache.computeIfAbsent(card.word() + "|" + reading, key -> {
            for (DictionaryEntry entry : reading.isEmpty() ? List.<DictionaryEntry>of() : dictionary.withReading(reading)) {
                if (!isSameWord(card.word(), reading, card.meaning(), entry)) {
                    return true;
                }
            }
            for (String character : QuizDictionary.kanjiIn(card.word())) {
                for (String lookAlike : dictionary.lookAlikes(character)) {
                    List<DictionaryEntry> swapped = dictionary.written(card.word().replace(character, lookAlike));
                    if (swapped.stream().anyMatch(entry -> !isSameWord(card.word(), reading, card.meaning(), entry))) {
                        return true;
                    }
                }
            }
            return false;
        });
    }

    /**
     * Why {@code choice} is like {@code target}, in a few words for after a question is answered:
     * "same sound", "looks alike", "shares a kanji", "almost the same sound", or "" if it isn't.
     */
    String likeness(Card target, QuizChoice choice) {
        String reading = readingOf(target);
        double sounds = soundScore(reading, choice.reading());
        double looks = lookScore(target.word(), choice.word());
        if (sounds >= SAME_SOUND) {
            return Text.get("likeness.sameSound");
        }
        if (looks >= LOOK_ALIKE_SINGLE_KANJI) {
            return Text.get("likeness.looksAlike");
        }
        if (looks >= SHARES_KANJI) {
            return Text.get("likeness.sharesKanji");
        }
        return sounds > 0 ? Text.get("likeness.almostSameSound") : "";
    }

    /**
     * Whether {@code entry} is really the word itself: the same spelling, its kanji spelling when
     * the word is written in kana, or another spelling with the same meaning.
     */
    private static boolean isSameWord(String word, String reading, String meaning, DictionaryEntry entry) {
        return entry.written().equals(word) || entry.reading().equals(word)
                || (entry.reading().equals(reading) && sameAnswer(shortMeaning(entry.firstMeaning()), meaning));
    }

    private static List<QuizChoice> closest(Map<QuizChoice, Double> scores, int most) {
        // A stable sort, so equally close words keep the dictionary's order.
        return scores.entrySet().stream()
                .sorted(Map.Entry.<QuizChoice, Double>comparingByValue().reversed())
                .limit(most)
                .map(Map.Entry::getKey)
                .toList();
    }

    /** Dictionary words that might be confusable with the target, to score with relation(). */
    private List<DictionaryEntry> relatedEntries(String word, String reading) {
        // Kept in the order found, so the same random seed always gives the same choices.
        Set<DictionaryEntry> related = new LinkedHashSet<>();
        if (!reading.isEmpty()) {
            related.addAll(dictionary.withReading(reading));
            for (String almost : oneKanaChanged(reading)) {
                related.addAll(dictionary.withReading(almost));
            }
        }
        for (String character : QuizDictionary.kanjiIn(word)) {
            related.addAll(dictionary.containingKanji(character));
            for (String lookAlike : dictionary.lookAlikes(character)) {
                related.addAll(dictionary.written(word.replace(character, lookAlike)));
                related.addAll(dictionary.written(lookAlike));
            }
        }
        return new ArrayList<>(related);
    }

    private void addRandom(
            Candidates candidates, List<DictionaryEntry> pool, double score, Random random) {
        if (pool.isEmpty()) {
            return;
        }
        for (int tries = 0; tries < 50 && candidates.size() < 10; tries++) {
            candidates.add(QuizChoice.of(pool.get(random.nextInt(pool.size()))), score);
        }
    }

    private String readingOf(Card card) {
        if (card.hasReading()) {
            return card.reading();
        }
        return isKana(card.word()) ? card.word() : "";
    }

    private PartOfSpeech kindOf(Card card) {
        for (DictionaryEntry entry : dictionary.written(card.word())) {
            if (!card.hasReading() || entry.reading().equals(card.reading())) {
                return entry.partOfSpeech();
            }
        }
        return PartOfSpeech.guessFromMeaning(card.meaning());
    }

    /** Every reading made by changing one kana in {@code reading}, such as はし → はち. */
    private static List<String> oneKanaChanged(String reading) {
        List<String> variants = new ArrayList<>();
        for (int i = 0; i < reading.length(); i++) {
            for (char kana : HIRAGANA.toCharArray()) {
                if (kana != reading.charAt(i)) {
                    variants.add(reading.substring(0, i) + kana + reading.substring(i + 1));
                }
            }
        }
        return variants;
    }

    private static boolean differsByOneKana(String first, String second) {
        if (first.length() != second.length()) {
            return false;
        }
        int differences = 0;
        for (int i = 0; i < first.length(); i++) {
            if (first.charAt(i) != second.charAt(i)) {
                differences++;
            }
        }
        return differences == 1;
    }

    private static boolean isKana(String text) {
        return !text.isEmpty() && text.codePoints().allMatch(codePoint -> {
            Character.UnicodeBlock block = Character.UnicodeBlock.of(codePoint);
            return block == Character.UnicodeBlock.HIRAGANA || block == Character.UnicodeBlock.KATAKANA
                    || codePoint == 'ー';
        });
    }

    /** The meaning as shown on a choice: notes in parentheses removed, and not too long. */
    static String shortMeaning(String meaning) {
        String withoutNotes = meaning.replaceAll("\\s*\\([^)]*\\)", "").strip();
        String shown = withoutNotes.isEmpty() ? meaning.strip() : withoutNotes;
        if (shown.length() <= MAX_MEANING_LENGTH) {
            return shown;
        }
        int cut = shown.lastIndexOf(' ', MAX_MEANING_LENGTH);
        return shown.substring(0, cut > 0 ? cut : MAX_MEANING_LENGTH) + "…";
    }

    /**
     * Whether two meanings are basically the same answer, like "to eat" and "eat (food)", so one
     * can't be a wrong choice for the other.
     */
    static boolean sameAnswer(String first, String second) {
        Set<String> firstWords = keyWords(first);
        Set<String> secondWords = keyWords(second);
        if (firstWords.isEmpty() || secondWords.isEmpty()) {
            return first.strip().equalsIgnoreCase(second.strip());
        }
        return firstWords.containsAll(secondWords) || secondWords.containsAll(firstWords);
    }

    private static Set<String> keyWords(String meaning) {
        String cleaned = meaning.toLowerCase()
                .replaceAll("\\([^)]*\\)", " ")
                .replaceAll("[^a-z' ]", " ");
        Set<String> words = new HashSet<>();
        for (String word : cleaned.trim().split("\\s+")) {
            words.add(stem(word));
        }
        words.removeAll(Set.of("", "to", "a", "an", "the", "be", "of", "one's", "something", "someone"));
        return words;
    }

    /** A rough base form, so "eating", "eats", and "eat" count as the same word. */
    private static String stem(String word) {
        if (word.endsWith("ing") && word.length() > 5) {
            return word.substring(0, word.length() - 3);
        }
        if (word.endsWith("ed") && word.length() > 4) {
            return word.substring(0, word.length() - 2);
        }
        if (word.endsWith("en") && word.length() > 4) {
            return word.substring(0, word.length() - 2);
        }
        if (word.endsWith("s") && !word.endsWith("ss") && word.length() > 3) {
            return word.substring(0, word.length() - 1);
        }
        return word;
    }

    /**
     * Wrong choices found so far, each with its best score. Skips the target word itself and any
     * word meaning basically the same thing, which would be a second right answer.
     */
    private static final class Candidates {

        private final Card target;
        private final Map<QuizChoice, Double> scores = new LinkedHashMap<>();

        Candidates(Card target) {
            this.target = target;
        }

        void add(QuizChoice choice, double score) {
            QuizChoice shown = new QuizChoice(choice.word(), choice.reading(), shortMeaning(choice.meaning()));
            if (shown.meaning().isEmpty() || isAnotherSpelling(shown)
                    || sameAnswer(shown.meaning(), target.meaning())) {
                return;
            }
            for (QuizChoice existing : List.copyOf(scores.keySet())) {
                // Two choices with the same word or meaning would look alike, so keep just one: the
                // more confusable. (Giving the kept one the other's score let an unrelated word in,
                // such as 行く taking 帰る's same-sound score for かえる, as their meanings overlap.)
                if (existing.word().equals(shown.word()) || sameAnswer(existing.meaning(), shown.meaning())) {
                    if (score > scores.get(existing)) {
                        scores.remove(existing);
                        scores.put(shown, score);
                    }
                    return;
                }
            }
            scores.put(shown, score);
        }

        /**
         * Whether {@code choice} is the target word itself, or the same word written another way:
         * in kana (おまわりさん for お巡りさん), or in kanji for a word written in kana. Those would
         * be second right answers even when their meanings are worded differently.
         */
        private boolean isAnotherSpelling(QuizChoice choice) {
            return choice.word().equals(target.word())
                    || (target.hasReading() && choice.word().equals(target.reading()))
                    || choice.reading().equals(target.word());
        }

        int size() {
            return scores.size();
        }

        /** The highest-scoring choices; ties are broken randomly so quizzes vary. */
        List<QuizChoice> best(int count, Random random) {
            List<QuizChoice> choices = new ArrayList<>(scores.keySet());
            Collections.shuffle(choices, random);
            choices.sort(Comparator.comparingDouble((QuizChoice choice) -> scores.get(choice)).reversed());
            return List.copyOf(choices.subList(0, Math.min(count, choices.size())));
        }
    }
}
