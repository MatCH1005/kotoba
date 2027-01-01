package com.matt.flashcards;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The common words of the dictionary, indexed for finding confusing wrong choices for quiz
 * questions: by spelling, reading, kanji, and kind of word, plus which kanji look alike.
 * Made by {@link JapaneseDictionary#forQuiz()}.
 */
final class QuizDictionary {

    /** Kanji whose parts overlap at least this much (shared parts ÷ all parts) look alike. */
    private static final double LOOK_ALIKE_OVERLAP = 0.5;

    private final List<DictionaryEntry> entries;
    private final Map<String, Set<String>> kanjiParts;
    private final Map<String, List<DictionaryEntry>> byWritten = new HashMap<>();
    private final Map<String, List<DictionaryEntry>> byReading = new HashMap<>();
    private final Map<String, List<DictionaryEntry>> byKanji = new HashMap<>();
    private final Map<PartOfSpeech, List<DictionaryEntry>> byPartOfSpeech = new HashMap<>();
    private final Map<String, Set<String>> lookAlikeCache = new HashMap<>();

    QuizDictionary(List<DictionaryEntry> entries, Map<String, Set<String>> kanjiParts) {
        this.entries = List.copyOf(entries);
        this.kanjiParts = Map.copyOf(kanjiParts);
        for (DictionaryEntry entry : this.entries) {
            byWritten.computeIfAbsent(entry.written(), key -> new ArrayList<>()).add(entry);
            byReading.computeIfAbsent(entry.reading(), key -> new ArrayList<>()).add(entry);
            byPartOfSpeech.computeIfAbsent(entry.partOfSpeech(), key -> new ArrayList<>()).add(entry);
            for (String kanji : kanjiIn(entry.written())) {
                byKanji.computeIfAbsent(kanji, key -> new ArrayList<>()).add(entry);
            }
        }
    }

    int size() {
        return entries.size();
    }

    List<DictionaryEntry> written(String written) {
        return byWritten.getOrDefault(written, List.of());
    }

    List<DictionaryEntry> withReading(String reading) {
        return byReading.getOrDefault(reading, List.of());
    }

    List<DictionaryEntry> containingKanji(String kanji) {
        return byKanji.getOrDefault(kanji, List.of());
    }

    List<DictionaryEntry> withPartOfSpeech(PartOfSpeech partOfSpeech) {
        return byPartOfSpeech.getOrDefault(partOfSpeech, List.of());
    }

    List<DictionaryEntry> all() {
        return entries;
    }

    /** Other kanji that share most of their parts with {@code kanji}, such as 太 for 大. */
    Set<String> lookAlikes(String kanji) {
        return lookAlikeCache.computeIfAbsent(kanji, key -> {
            Set<String> parts = kanjiParts.get(key);
            Set<String> similar = new HashSet<>();
            if (parts == null) {
                return similar;
            }
            for (Map.Entry<String, Set<String>> other : kanjiParts.entrySet()) {
                if (!other.getKey().equals(key) && overlap(parts, other.getValue()) >= LOOK_ALIKE_OVERLAP) {
                    similar.add(other.getKey());
                }
            }
            return similar;
        });
    }

    /** The kanji characters in {@code text}, in order, without repeats. */
    static List<String> kanjiIn(String text) {
        List<String> kanji = new ArrayList<>();
        text.codePoints()
                .filter(codePoint -> Character.UnicodeScript.of(codePoint) == Character.UnicodeScript.HAN)
                .mapToObj(Character::toString)
                .distinct()
                .forEach(kanji::add);
        return kanji;
    }

    private static double overlap(Set<String> first, Set<String> second) {
        Set<String> shared = new HashSet<>(first);
        shared.retainAll(second);
        Set<String> all = new HashSet<>(first);
        all.addAll(second);
        return (double) shared.size() / all.size();
    }
}
