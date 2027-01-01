package com.matt.flashcards;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Kanji for kana typed with the あ switch, like a Japanese keyboard: かんじ → 漢字, 感じ, 幹事.
 * Conjugated verbs and adjectives work too (たべた → 食べた), using the same rules that turn
 * 食べた back into 食べる elsewhere in the app. For a longer stretch of kana, the suggestions are
 * for the word at its end (わたしはがくせい → 学生).
 */
final class KanjiSuggestions {

    /** Most suggestions offered at once. */
    static final int MOST = 9;
    private static final int LONGEST_WORD = 12;

    /**
     * One suggestion: the text to put in, how many kana at the end of the typed text it
     * replaces, and its meaning to show beside it.
     */
    record Suggestion(String text, int replaces, String meaning) {
    }

    private final Map<String, List<DictionaryEntry>> byReading = new HashMap<>();

    /** Indexes {@code entries} by their reading; with the full dictionary this takes a moment. */
    KanjiSuggestions(List<DictionaryEntry> entries) {
        for (DictionaryEntry entry : entries) {
            // Only words written with kanji are worth suggesting; kana words are typed as they are.
            if (!entry.written().equals(entry.reading()) && !Romaji.isAllKana(entry.written())) {
                byReading.computeIfAbsent(Romaji.toHiragana(entry.reading()), key -> new ArrayList<>()).add(entry);
            }
        }
        // Everyday words first.
        byReading.values().forEach(list -> list.sort((a, b) -> Boolean.compare(b.common(), a.common())));
    }

    /**
     * Suggestions for the kana at the end of {@code typed}, longest word first, everyday words
     * first, each written form once, at most {@link #MOST}.
     */
    List<Suggestion> forKana(String typed) {
        String kana = trailingHiragana(typed);
        Map<String, Suggestion> found = new LinkedHashMap<>();
        for (int length = Math.min(kana.length(), LONGEST_WORD); length >= 1 && found.size() < MOST; length--) {
            String word = kana.substring(kana.length() - length);
            // A single kana only gets suggestions when it's all that was typed, to avoid noise.
            if (length == 1 && kana.length() > 1) {
                break;
            }
            List<Suggestion> forWord = new ArrayList<>();
            for (DictionaryEntry entry : byReading.getOrDefault(word, List.of())) {
                forWord.add(new Suggestion(entry.written(), length, entry.firstMeaning()));
            }
            forWord.addAll(conjugated(word, length));
            for (Suggestion suggestion : forWord) {
                if (found.size() < MOST) {
                    found.putIfAbsent(suggestion.text(), suggestion);
                }
            }
        }
        return List.copyOf(found.values());
    }

    /** Verbs and adjectives that {@code word} is a conjugated form of, written with their kanji. */
    private List<Suggestion> conjugated(String word, int length) {
        List<Suggestion> common = new ArrayList<>();
        List<Suggestion> rare = new ArrayList<>();
        for (String dictionaryForm : SentenceWords.dictionaryForms(word)) {
            // Many nouns become verbs with する (勉強 → 勉強する), and the dictionary lists only the
            // noun, so べんきょうした is the noun 勉強 with the ending した as typed.
            if (dictionaryForm.endsWith("する") && dictionaryForm.length() > 2) {
                String noun = dictionaryForm.substring(0, dictionaryForm.length() - 2);
                if (word.startsWith(noun)) {
                    for (DictionaryEntry entry : byReading.getOrDefault(noun, List.of())) {
                        // Only everyday words, or every kanji read like the start (今日した, 京した) would show up.
                        if (entry.common()) {
                            common.add(new Suggestion(entry.written() + word.substring(noun.length()),
                                    length, entry.firstMeaning() + " (" + entry.written() + "する)"));
                        }
                    }
                }
            }
            for (DictionaryEntry entry : byReading.getOrDefault(dictionaryForm, List.of())) {
                if (entry.partOfSpeech() != PartOfSpeech.VERB && entry.partOfSpeech() != PartOfSpeech.ADJECTIVE) {
                    continue;
                }
                String written = withEnding(entry, word);
                if (written != null) {
                    (entry.common() ? common : rare).add(new Suggestion(written, length,
                            entry.firstMeaning() + " (" + entry.written() + ")"));
                }
            }
        }
        common.addAll(rare);
        return common;
    }

    /**
     * {@code entry} written with the ending of {@code typed}: the kanji part of the word, then
     * the kana as typed after it. 食べる with たべた gives 食べた; 来る with きた gives 来た.
     */
    static String withEnding(DictionaryEntry entry, String typed) {
        String written = entry.written();
        String reading = Romaji.toHiragana(entry.reading());
        // The kana ending the written form and the reading share, such as べる in 食べる / たべる.
        int shared = 0;
        while (shared < written.length() && shared < reading.length()
                && written.charAt(written.length() - 1 - shared) == reading.charAt(reading.length() - 1 - shared)) {
            shared++;
        }
        String kanjiPart = written.substring(0, written.length() - shared);
        String kanjiReading = reading.substring(0, reading.length() - shared);
        if (kanjiPart.isEmpty()) {
            return null;
        }
        if (written.equals("来る")) {
            // 来's own reading changes with its ending (きた, こない, くる), so match any of the three.
            return !typed.isEmpty() && "きこく".indexOf(typed.charAt(0)) >= 0 ? "来" + typed.substring(1) : null;
        }
        return typed.startsWith(kanjiReading) ? kanjiPart + typed.substring(kanjiReading.length()) : null;
    }

    /** The hiragana at the end of {@code typed}, such as かんじ in "I like かんじ". */
    static String trailingHiragana(String typed) {
        int start = typed.length();
        while (start > 0) {
            char c = typed.charAt(start - 1);
            if ((c >= 'ぁ' && c <= 'ゖ') || c == 'ー') {
                start--;
            } else {
                break;
            }
        }
        return typed.substring(start);
    }
}
