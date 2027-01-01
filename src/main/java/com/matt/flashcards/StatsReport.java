package com.matt.flashcards;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The Stats page's story cards, like a music app's year in review: one highlight each, with a
 * big number, a small picture, and a button for what to do next. Practice cards cover the chosen
 * {@link Period}; word and grammar cards are "so far", since the app doesn't record when a word
 * was added or mastered. A card with nothing to show (no mix-ups yet, say) is left out.
 */
final class StatsReport {

    /** The time the practice cards cover. */
    enum Period {
        WEEK,
        MONTH,
        ALL_TIME;

        private String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** The first card's line above the number, such as "This week you answered". */
        String answeredLead() {
            return Text.get("stats.answered." + key());
        }

        /** The closing card's line, such as "That's all for this week". */
        String ending() {
            return Text.get("stats.ending." + key());
        }

        /** The first day it covers, up to {@code today}: this Monday, the 1st, or any day at all. */
        LocalDate start(LocalDate today) {
            return switch (this) {
                case WEEK -> today.with(DayOfWeek.MONDAY);
                case MONTH -> today.withDayOfMonth(1);
                case ALL_TIME -> LocalDate.MIN;
            };
        }

        @Override
        public String toString() {
            return Text.get("period." + key());
        }
    }

    /** A card's small picture. */
    sealed interface Picture permits Bars, Ring, Split {
    }

    /**
     * One bar per day, as tall as that day's questions, with a label under each (or none) and one
     * day picked out ({@code highlight}, or -1).
     */
    record Bars(List<Integer> values, List<String> labels, int highlight) implements Picture {
    }

    /** A ring filled to {@code fraction} (0 to 1). */
    record Ring(double fraction) implements Picture {
    }

    /** One bar split into mastered, learning, struggling, and new words. */
    record Split(int mastered, int learning, int struggling, int newWords) implements Picture {
    }

    /** What a card's button does. */
    enum ActionKind { QUIZ, DECKS, DECK, QUIZ_WORD, QUIZ_MIX_UPS, LESSON }

    /** A card's button: its label and what it does, with the deck, word, or lesson it's about. */
    record Action(String label, ActionKind kind, Deck deck, Card card, String lessonId) {

        static Action of(String label, ActionKind kind) {
            return new Action(label, kind, null, null, null);
        }
    }

    /**
     * One card: a line above, the big number or word, a line below it, a smaller note, and a
     * picture and button (either may be null).
     */
    record StatCard(String caption, String big, String unit, String note, Picture picture, Action action) {
    }

    /** Days shown as bars for "all time": the most recent ones. */
    static final int ALL_TIME_BARS = 30;


    private StatsReport() {
    }

    /**
     * The cards for {@code period}, in order: practice, words, toughest, grammar, and a closing card.
     *
     * @param dailyGoal today's goal, used to count the days it was met
     * @param lessonsFinished how many grammar lessons are finished at each level (N5, then N4)
     * @param lessonsPerLevel how many lessons each level has
     * @param nextLessonId the first unfinished grammar lesson, or null if all are finished
     */
    static List<StatCard> cards(Period period, LocalDate today, PracticeLog log, List<Card> cards, List<Deck> decks,
            int dailyGoal, List<Integer> lessonsFinished, int lessonsPerLevel, String nextLessonId) {
        List<StatCard> report = new ArrayList<>();
        List<PracticeLog.DatedDay> days = log.practicedBetween(period.start(today), today);
        int answered = days.stream().mapToInt(day -> day.day().answered()).sum();
        int right = days.stream().mapToInt(day -> day.day().right()).sum();
        List<LocalDate> barDays = barDays(period, today);
        List<Integer> perDay = barDays.stream().map(day -> log.dayOn(day).answered()).toList();
        List<String> labels = period == Period.WEEK ? List.of(Text.get("stats.weekdays").split(",")) : List.of();
        Action takeAQuiz = Action.of(Text.get("stats.takeQuiz"), ActionKind.QUIZ);
        Locale locale = Text.language().locale();

        report.add(new StatCard(period.answeredLead(), String.valueOf(answered), noun(answered, "quizQuestion"),
                answered == 0 ? Text.get("stats.noAnswers")
                        : Text.get("stats.onDays", Text.count("count.days", days.size())),
                new Bars(perDay, labels, -1), takeAQuiz));
        if (answered > 0) {
            report.add(new StatCard(Text.get("stats.youGot"), Math.round(100f * right / answered) + "%",
                    Text.get("stats.right"), Text.get("stats.rightOf", right, Text.count("count.answers", answered)),
                    new Ring((double) right / answered), takeAQuiz));
            PracticeLog.DatedDay best = days.stream()
                    .max(Comparator.comparingInt((PracticeLog.DatedDay day) -> day.day().answered()))
                    .orElseThrow();
            report.add(new StatCard(Text.get("stats.bestDay"),
                    best.date().format(DateTimeFormatter.ofPattern(Text.get("stats.dayPattern"), locale)),
                    Text.count("count.questions", best.day().answered()),
                    Text.get("stats.weekday", best.date().getDayOfWeek().getDisplayName(TextStyle.FULL, locale)),
                    new Bars(perDay, labels, barDays.indexOf(best.date())), takeAQuiz));
            long goalDays = days.stream().filter(day -> DailyGoal.isMet(day.day().answered(), dailyGoal)).count();
            long daysSoFar = period == Period.ALL_TIME ? days.size()
                    : barDays.stream().filter(day -> !day.isAfter(today)).count();
            report.add(new StatCard(Text.get("stats.goal"), String.valueOf(goalDays),
                    noun((int) goalDays, "day"), Text.get("stats.goalNote", dailyGoal),
                    new Ring((double) goalDays / Math.max(1, daysSoFar)), takeAQuiz));
        }

        if (!cards.isEmpty()) {
            DeckProgress words = DeckProgress.of(cards);
            report.add(new StatCard(Text.get("stats.mastered"), String.valueOf(words.masteredCount()),
                    noun(words.masteredCount(), "word"), Text.get("stats.masteredNote", words.learningCount(),
                            words.strugglingCount(), words.newCount()),
                    new Split(words.masteredCount(), words.learningCount(), words.strugglingCount(), words.newCount()),
                    Action.of(Text.get("stats.openDecks"), ActionKind.DECKS)));
        }
        strongestDeck(cards, decks).ifPresent(report::add);
        mostMissedWord(cards).ifPresent(report::add);
        mixUpToWatch(cards).ifPresent(report::add);

        int finished = lessonsFinished.stream().mapToInt(Integer::intValue).sum();
        int total = lessonsPerLevel * lessonsFinished.size();
        Action lesson = nextLessonId == null ? null
                : new Action(Text.get(finished == 0 ? "stats.startLesson1" : "stats.nextLesson"), ActionKind.LESSON,
                        null, null, nextLessonId);
        report.add(new StatCard(Text.get("stats.grammar"), Text.get("stats.ofTotal", finished, total), "",
                finished == 0 ? Text.get("stats.grammarStart")
                        : Text.get("stats.grammarN5", lessonsFinished.get(0), lessonsPerLevel)
                                + (lessonsFinished.size() > 1
                                        ? "  ·  " + Text.get("stats.grammarN4", lessonsFinished.get(1), lessonsPerLevel)
                                        : ""),
                new Ring(total == 0 ? 0 : (double) finished / total), lesson));
        // A last card to close the story, like the end of a year in review.
        report.add(new StatCard(period.ending(), "おつかれさま", Text.get("stats.goodWork"), Text.get("stats.seeAgain"),
                null, null));
        return report;
    }

    /** The days shown as bars: this week's seven, this month's so far, or the last {@link #ALL_TIME_BARS}. */
    static List<LocalDate> barDays(Period period, LocalDate today) {
        LocalDate first = switch (period) {
            case WEEK, MONTH -> period.start(today);
            case ALL_TIME -> today.minusDays(ALL_TIME_BARS - 1);
        };
        LocalDate last = period == Period.WEEK ? first.plusDays(6) : today;
        return first.datesUntil(last.plusDays(1)).toList();
    }

    /** The deck with the most of its words learned, if any deck has started. */
    private static Optional<StatCard> strongestDeck(List<Card> cards, List<Deck> decks) {
        Deck best = null;
        DeckProgress bestProgress = null;
        for (Deck deck : decks) {
            DeckProgress progress = DeckProgress.of(cards.stream().filter(card -> card.isIn(deck)).toList());
            boolean better = bestProgress == null || progress.percentLearned() > bestProgress.percentLearned();
            if (progress.total() > 0 && better) {
                best = deck;
                bestProgress = progress;
            }
        }
        if (best == null || bestProgress.percentLearned() == 0) {
            return Optional.empty();
        }
        return Optional.of(new StatCard(Text.get("stats.strongest"), best.name(),
                Text.get("decks.learned", bestProgress.percentLearned()), Text.count("count.words", bestProgress.total()),
                new Ring(bestProgress.percentLearned() / 100.0),
                new Action(Text.get("stats.openDeck", best.name()), ActionKind.DECK, best, null, null)));
    }

    /** The word answered wrongly most often, if any. */
    private static Optional<StatCard> mostMissedWord(List<Card> cards) {
        return cards.stream()
                .filter(card -> card.progress().timesWrong() > 0)
                .max(Comparator.comparingInt((Card card) -> card.progress().timesWrong()))
                .map(card -> new StatCard(Text.get("stats.mostMissed"), card.word(), card.reading(),
                        Text.get("stats.missedNote", Text.count("count.times", card.progress().timesWrong()),
                                card.meaning()), null,
                        new Action(Text.get("stats.quizWord"), ActionKind.QUIZ_WORD, null, card, null)));
    }

    /** A pair of words mixed up in quizzes and not yet cleared: the one from the most-missed word. */
    private static Optional<StatCard> mixUpToWatch(List<Card> cards) {
        return cards.stream()
                .filter(card -> !card.mixUps().isEmpty())
                .max(Comparator.comparingInt((Card card) -> card.progress().timesWrong()))
                .map(card -> {
                    MixUp mixUp = card.mixUps().getFirst();
                    return new StatCard(Text.get("stats.mixUp"), card.word() + " ↔ " + mixUp.with().word(), "",
                            Text.get("stats.mixUpNote", card.meaning(), mixUp.with().meaning()), null,
                            Action.of(Text.get("stats.quizMixUps"), ActionKind.QUIZ_MIX_UPS));
                });
    }

    /**
     * "word" or "words", for under a big number that already shows the count; {@code thing} is
     * the unit's name in {@link Text}, such as "word" for stats.unit.word.
     */
    private static String noun(int count, String thing) {
        return Text.count("stats.unit." + thing, count);
    }
}
