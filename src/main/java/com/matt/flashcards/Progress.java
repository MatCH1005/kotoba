package com.matt.flashcards;

import java.util.ArrayList;
import java.util.List;

/**
 * A word's review history: how many times the user knew it or didn't, their most recent answers
 * (true = knew it), which decide its {@link MasteryLabel}, and the words they mixed it up with.
 */
public record Progress(int timesCorrect, int timesWrong, List<Boolean> recentAnswers, List<MixUp> mixUps) {

    /** How many recent answers the label looks at. */
    static final int RECENT_WINDOW = 4;

    /** Missing this many of the recent answers makes a word Struggling. */
    static final int STRUGGLING_MISSES = 2;

    public static final Progress NONE = new Progress(0, 0, List.of());

    public Progress {
        if (timesCorrect < 0 || timesWrong < 0) {
            throw new IllegalArgumentException("Answer counts cannot be negative.");
        }
        recentAnswers = recentAnswers == null ? List.of() : lastWindow(recentAnswers);
        // Words saved before mix-ups were remembered have none.
        mixUps = mixUps == null ? List.of() : List.copyOf(mixUps);
    }

    /** A history with no mix-ups. */
    public Progress(int timesCorrect, int timesWrong, List<Boolean> recentAnswers) {
        this(timesCorrect, timesWrong, recentAnswers, List.of());
    }

    public MasteryLabel label() {
        if (recentAnswers.isEmpty()) {
            return timesCorrect + timesWrong == 0 ? MasteryLabel.NEW : MasteryLabel.LEARNING;
        }
        long misses = recentAnswers.stream().filter(knewIt -> !knewIt).count();
        if (misses >= STRUGGLING_MISSES) {
            return MasteryLabel.STRUGGLING;
        }
        if (misses == 0 && recentAnswers.size() == RECENT_WINDOW) {
            return MasteryLabel.MASTERED;
        }
        return MasteryLabel.LEARNING;
    }

    /** Records one quiz answer. */
    public Progress withAnswer(boolean knewIt) {
        List<Boolean> answers = new ArrayList<>(recentAnswers);
        answers.add(knewIt);
        return new Progress(
                timesCorrect + (knewIt ? 1 : 0), timesWrong + (knewIt ? 0 : 1), answers, mixUps);
    }

    /**
     * Records one quiz answer where {@code picked} was chosen from {@code choices}: a wrong pick
     * becomes a mix-up (or starts its count again), and a right one counts toward clearing every
     * mix-up whose other word was among the choices.
     */
    public Progress withQuizAnswer(boolean knewIt, QuizChoice picked, List<QuizChoice> choices) {
        return withAnswer(knewIt).withMixUps(mixUpsAfter(mixUps, knewIt, picked, choices));
    }

    /** This history with {@code newMixUps} instead of its mix-ups. */
    public Progress withMixUps(List<MixUp> newMixUps) {
        return new Progress(timesCorrect, timesWrong, recentAnswers, newMixUps);
    }

    /**
     * Changes the most recent answer from wrong to right, for when the user says the quiz
     * marked them wrong unfairly (for example, a misclick).
     *
     * @throws IllegalStateException if the most recent answer was not wrong
     */
    public Progress withLastWrongAnswerCountedRight() {
        if (recentAnswers.isEmpty() || recentAnswers.getLast() || timesWrong == 0) {
            throw new IllegalStateException("The last answer was not wrong.");
        }
        List<Boolean> answers = new ArrayList<>(recentAnswers);
        answers.set(answers.size() - 1, true);
        return new Progress(timesCorrect + 1, timesWrong - 1, answers, mixUps);
    }

    /** {@code before}'s mix-ups after one answer (see {@link #withQuizAnswer}). */
    static List<MixUp> mixUpsAfter(List<MixUp> before, boolean knewIt, QuizChoice picked, List<QuizChoice> choices) {
        List<MixUp> after = new ArrayList<>();
        for (MixUp mixUp : before) {
            if (!knewIt && mixUp.isWith(picked)) {
                continue;
            }
            boolean wasAChoice = choices.stream().anyMatch(mixUp::isWith);
            if (knewIt && wasAChoice) {
                if (mixUp.rightInARow() + 1 < MixUp.CLEARED_AFTER) {
                    after.add(new MixUp(mixUp.with(), mixUp.rightInARow() + 1));
                }
            } else {
                after.add(mixUp);
            }
        }
        if (!knewIt) {
            after.add(new MixUp(picked, 0));
        }
        return after;
    }

    private static List<Boolean> lastWindow(List<Boolean> answers) {
        int start = Math.max(0, answers.size() - RECENT_WINDOW);
        return List.copyOf(answers.subList(start, answers.size()));
    }
}
