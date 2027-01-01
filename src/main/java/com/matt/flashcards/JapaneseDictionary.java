package com.matt.flashcards;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;

/**
 * The bundled Japanese–English dictionary: about 219,000 words from JMdict, plus which parts each
 * kanji is made of from KRADFILE (both © EDRDG, CC BY-SA 4.0), built by
 * {@code gradlew buildDictionary}. The Dictionary tab searches all of it; the quiz uses only the
 * common words for its wrong choices.
 */
final class JapaneseDictionary {

    /**
     * A page of search results: the best matches shown, and how many words matched in all.
     *
     * @param readAs the hiragana that romaji was read as when that found the best words (such as
     *     たべる for "taberu"), or "" if the query as typed did
     */
    record SearchResult(List<DictionaryEntry> shown, int totalMatches, String readAs) {

        SearchResult(List<DictionaryEntry> shown, int totalMatches) {
            this(shown, totalMatches, "");
        }
    }

    private static final String RESOURCE = "dictionary.tsv.gz";

    private final List<DictionaryEntry> entries;
    private final Map<String, Set<String>> kanjiParts;
    // Search keys worked out once, so each search only compares strings.
    private final String[] searchWritten;
    private final String[] searchReading;
    private final String[] searchMeaning;
    private QuizDictionary quizDictionary;
    private SentenceWords sentenceWords;
    private KanjiSuggestions kanjiSuggestions;

    JapaneseDictionary(List<DictionaryEntry> entries, Map<String, Set<String>> kanjiParts) {
        this.entries = List.copyOf(entries);
        this.kanjiParts = Map.copyOf(kanjiParts);
        searchWritten = new String[this.entries.size()];
        searchReading = new String[this.entries.size()];
        searchMeaning = new String[this.entries.size()];
        for (int i = 0; i < this.entries.size(); i++) {
            DictionaryEntry entry = this.entries.get(i);
            searchWritten[i] = WordSearch.normalize(entry.written());
            searchReading[i] = WordSearch.normalize(entry.reading());
            searchMeaning[i] = WordSearch.normalize(entry.meaning());
        }
    }

    /** Loads the dictionary bundled with the app. This takes a second or two. */
    static JapaneseDictionary load() throws IOException {
        try (InputStream resource = JapaneseDictionary.class.getResourceAsStream(RESOURCE)) {
            if (resource == null) {
                throw new IOException("The dictionary file is missing from the app.");
            }
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(new GZIPInputStream(resource), StandardCharsets.UTF_8));
            List<DictionaryEntry> entries = new ArrayList<>();
            Map<String, Set<String>> parts = new HashMap<>();
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                String[] fields = line.split("\t", -1);
                if (fields[0].equals("W") && fields.length == 6) {
                    entries.add(new DictionaryEntry(fields[1], fields[2],
                            PartOfSpeech.fromCode(fields[3]), fields[4].equals("1"), fields[5]));
                } else if (fields[0].equals("K") && fields.length == 3) {
                    parts.put(fields[1], Set.of(fields[2].split(" ")));
                }
            }
            return new JapaneseDictionary(entries, parts);
        }
    }

    int size() {
        return entries.size();
    }

    /** The common words only, indexed for finding confusing quiz choices. */
    synchronized QuizDictionary forQuiz() {
        if (quizDictionary == null) {
            quizDictionary = new QuizDictionary(
                    entries.stream().filter(DictionaryEntry::common).toList(), kanjiParts);
        }
        return quizDictionary;
    }

    /** Kanji for typed kana, for the あ switch; indexed the first time it is used. */
    synchronized KanjiSuggestions kanjiSuggestions() {
        if (kanjiSuggestions == null) {
            kanjiSuggestions = new KanjiSuggestions(entries);
        }
        return kanjiSuggestions;
    }

    /** Splits Japanese sentences into this dictionary's words; indexed the first time it is used. */
    synchronized SentenceWords sentenceWords() {
        if (sentenceWords == null) {
            sentenceWords = new SentenceWords(entries);
        }
        return sentenceWords;
    }

    /**
     * Words whose Japanese, reading, or English contains {@code query}, best matches first: exact
     * matches, then words starting with the query, then the rest, with common words and words
     * with fewer meanings first within each group. At most {@code limit} are returned.
     */
    SearchResult search(String query, int limit) {
        return search(query, List.of(), limit);
    }

    /**
     * Like {@link #search}, but romaji such as "taberu" also finds the words read that way
     * (食べる), so words can be looked up without switching the keyboard to あ. Each word is ranked
     * by its better match, so 猫 (exactly ねこ) comes before words whose English only contains
     * "neko"; English still wins where it matches as well, as "sake" finds 酒 either way.
     */
    SearchResult searchAllowingRomaji(String query, int limit) {
        return KanaInput.romajiAsHiragana(query)
                .map(hiragana -> {
                    // は as a particle is written は but read "wa": konnichiwa is こんにちは.
                    List<String> readings = hiragana.endsWith("わ")
                            ? List.of(hiragana, hiragana.substring(0, hiragana.length() - 1) + "は")
                            : List.of(hiragana);
                    return search(query, readings, limit);
                })
                .orElseGet(() -> search(query, limit));
    }

    /**
     * Searches for {@code query} and also for each of {@code readings} (kana the query was read
     * as), ranking each word by its best match. The result's readAs is non-empty if a word shown
     * matched a reading better than the query itself: the reading the best such word matched.
     */
    private SearchResult search(String query, List<String> readings, int limit) {
        String wanted = WordSearch.normalize(query);
        if (wanted.isEmpty()) {
            return new SearchResult(List.of(), 0);
        }
        String wantedVerb = "to " + wanted;
        // Each match is {rank, entry index, 1 + the reading it matched better than the query as
        // typed, or 0 if none did}.
        List<int[]> matches = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            int asTyped = rank(i, wanted, wantedVerb);
            int asRead = -1;
            int readingMatched = 0;
            for (int r = 0; r < readings.size(); r++) {
                int rank = rank(i, readings.get(r), readings.get(r));
                if (rank >= 0 && (asRead < 0 || rank < asRead)) {
                    asRead = rank;
                    readingMatched = r + 1;
                }
            }
            boolean byReading = asRead >= 0 && (asTyped < 0 || asRead < asTyped);
            int rank = byReading ? asRead : asTyped;
            if (rank >= 0) {
                matches.add(new int[] {rank, i, byReading ? readingMatched : 0});
            }
        }
        // Within each group: common words first, then words with fewer meanings (so "to eat"
        // alone beats "to eat; to drink; to smoke"), then shorter words.
        matches.sort(Comparator.<int[]>comparingInt(match -> match[0])
                .thenComparing(match -> !entries.get(match[1]).common())
                .thenComparingInt(match -> searchMeaning[match[1]].split("; ").length)
                .thenComparingInt(match -> entries.get(match[1]).written().length())
                .thenComparingInt(match -> match[1]));
        List<int[]> best = matches.stream().limit(limit).toList();
        List<DictionaryEntry> shown = best.stream().map(match -> entries.get(match[1])).toList();
        String readAs = best.stream().filter(match -> match[2] > 0).findFirst()
                .map(match -> readings.get(match[2] - 1)).orElse("");
        return new SearchResult(shown, matches.size(), readAs);
    }

    /** 0 for an exact match, 1 for a match at the start, 2 for a match anywhere, -1 for none. */
    private int rank(int index, String wanted, String wantedVerb) {
        String written = searchWritten[index];
        String reading = searchReading[index];
        String meaning = searchMeaning[index];
        boolean anywhere = written.contains(wanted) || reading.contains(wanted) || meaning.contains(wanted);
        if (!anywhere) {
            return -1;
        }
        boolean exactGloss = false;
        boolean glossStarts = false;
        for (String gloss : meaning.split("; ")) {
            exactGloss |= gloss.equals(wanted) || gloss.equals(wantedVerb);
            glossStarts |= gloss.startsWith(wanted) || gloss.startsWith(wantedVerb);
        }
        if (written.equals(wanted) || reading.equals(wanted) || exactGloss) {
            return 0;
        }
        if (written.startsWith(wanted) || reading.startsWith(wanted) || glossStarts) {
            return 1;
        }
        return 2;
    }
}
