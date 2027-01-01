package com.matt.flashcards;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.IntStream;

/**
 * One quiz: a list of questions, each showing one side of a card (the Japanese word or its
 * meaning) and four choices for the other side. Quiz answers are the only thing that changes a
 * word's progress.
 */
final class QuizSession {

    /** How many wrong choices each question gets, besides the right one. */
    static final int WRONG_CHOICES = 3;

    /** The order words are asked in. */
    enum Order {
        WEAKEST_FIRST,
        RANDOM;

        @Override
        public String toString() {
            return Text.get("order." + name().toLowerCase(Locale.ROOT));
        }
    }

    /** A question about the card at {@code cardIndex}; {@code choices} includes the right one. */
    record Question(int cardIndex, QuestionType type, List<QuizChoice> choices, int rightChoice) {

        /** What the button for choice {@code choice} shows. */
        String choiceText(int choice) {
            return type.choiceText(choices.get(choice));
        }
    }

    /** A question answered wrongly: the word, and the choice the user picked instead. */
    record Miss(int cardIndex, QuizChoice picked) {
    }

    /**
     * How many confusing choices are found for each word; each question uses a random few of
     * them, so a word asked more than once gets a different mix.
     */
    private static final int CHOICE_POOL = 6;

    private final List<Card> cards;
    private final List<Integer> cardIndices;
    private final List<QuestionType> types;
    private final DistractorPicker picker;
    private final Random random;
    private final Map<Integer, Question> builtQuestions = new HashMap<>();
    private final Map<Integer, List<QuizChoice>> choicePools = new HashMap<>();
    private final Set<Integer> askedBefore = new HashSet<>();
    private final List<Miss> misses = new ArrayList<>();
    private final boolean mixUpsAsChoices;
    private int position = 0;
    private int score = 0;
    private Integer pickedChoice;
    private boolean countedAsRight = false;
    /** The current question's word as it was before it was answered, to undo a mix-up on "count as right". */
    private Card beforeAnswer;

    /**
     * Sets up a quiz with one question per entry in {@code cardIndices}, each of a type chosen at
     * random from {@code types}. Questions are built when they are reached, so even a long quiz
     * starts right away. Answers replace cards in {@code cards} with updated copies, so the
     * caller sees the new progress.
     */
    QuizSession(
            List<Card> cards,
            List<Integer> cardIndices,
            List<QuestionType> types,
            DistractorPicker picker,
            Random random) {
        this(cards, cardIndices, types, picker, random, false);
    }

    /**
     * Like the constructor above; with {@code mixUpsAsChoices}, each question's wrong choices
     * start with the words the user mixed that word up with, so they have to tell them apart.
     */
    QuizSession(
            List<Card> cards,
            List<Integer> cardIndices,
            List<QuestionType> types,
            DistractorPicker picker,
            Random random,
            boolean mixUpsAsChoices) {
        if (types.isEmpty()) {
            throw new IllegalArgumentException(Text.get("quiz.chooseType"));
        }
        this.cards = cards;
        this.cardIndices = List.copyOf(cardIndices);
        this.types = List.copyOf(types);
        this.picker = picker;
        this.random = random;
        this.mixUpsAsChoices = mixUpsAsChoices;
    }

    private Question buildQuestion(int questionPosition) {
        int index = cardIndices.get(questionPosition);
        List<QuizChoice> pool = choicePools.computeIfAbsent(index, key -> {
            List<Card> otherCards = new ArrayList<>(cards);
            otherCards.remove((int) key);
            return picker.pick(cards.get(key), otherCards, CHOICE_POOL, random);
        });
        // The first time a word is asked it gets its most confusing choices (the pool is best
        // first); when it comes up again in a long quiz, a random mix from the pool.
        List<QuizChoice> wrong = new ArrayList<>(pool);
        if (!askedBefore.add(index)) {
            Collections.shuffle(wrong, random);
        }
        QuizChoice rightAnswer = QuizChoice.of(cards.get(index));
        List<QuizChoice> choices = new ArrayList<>();
        if (mixUpsAsChoices) {
            for (MixUp mixUp : cards.get(index).mixUps()) {
                if (choices.size() < WRONG_CHOICES && !mixUp.isWith(rightAnswer)) {
                    choices.add(mixUp.with());
                }
            }
        }
        for (QuizChoice choice : wrong) {
            if (choices.size() < WRONG_CHOICES && choices.stream().noneMatch(chosen -> sameWord(chosen, choice))) {
                choices.add(choice);
            }
        }
        choices.add(rightAnswer);
        Collections.shuffle(choices, random);
        QuestionType type = types.get(random.nextInt(types.size()));
        return new Question(index, type, List.copyOf(choices), choices.indexOf(rightAnswer));
    }

    /** The most questions one quiz can have, so a typo like 50000 can't freeze the app. */
    static final int MAX_QUESTIONS = 1000;

    /**
     * Picks which cards a quiz asks about, one per question: {@code count} questions (0 means one
     * per word) on the cards matching {@code inDeck}. If there are fewer words than questions, the
     * words are asked again in new shuffled rounds. With fewer questions than words, the weakest
     * words (or random ones) are chosen.
     */
    static List<Integer> chooseCards(
            List<Card> cards, Predicate<Card> inDeck, int count, Order order, Random random) {
        List<Integer> indices = new ArrayList<>(IntStream.range(0, cards.size())
                .filter(index -> inDeck.test(cards.get(index)))
                .boxed()
                .toList());
        if (indices.isEmpty()) {
            return List.of();
        }
        Collections.shuffle(indices, random);
        if (order == Order.WEAKEST_FIRST) {
            indices.sort(Comparator.comparingDouble(index -> cards.get(index).label().credit()));
        }
        int questions = count > 0 ? Math.min(count, MAX_QUESTIONS) : indices.size();
        List<Integer> asked = new ArrayList<>();
        // First round: the chosen words in a mixed order, so the quiz doesn't start with all the
        // hard ones. Later rounds repeat every word, reshuffled.
        List<Integer> round = new ArrayList<>(indices.subList(0, Math.min(questions, indices.size())));
        while (asked.size() < questions) {
            Collections.shuffle(round, random);
            // Don't ask the same word twice in a row where one round meets the next.
            if (!asked.isEmpty() && round.size() > 1 && round.getFirst().equals(asked.getLast())) {
                Collections.swap(round, 0, round.size() - 1);
            }
            asked.addAll(round.subList(0, Math.min(round.size(), questions - asked.size())));
            round = new ArrayList<>(indices);
        }
        return asked;
    }

    int size() {
        return cardIndices.size();
    }

    boolean isFinished() {
        return position >= cardIndices.size();
    }

    /** The 1-based number of the current question, for showing "Question 3 of 10". */
    int currentNumber() {
        return position + 1;
    }

    Question currentQuestion() {
        if (isFinished()) {
            throw new IllegalStateException("The quiz is over.");
        }
        return builtQuestions.computeIfAbsent(position, this::buildQuestion);
    }

    Card currentCard() {
        return cards.get(currentQuestion().cardIndex());
    }

    boolean isAnswered() {
        return pickedChoice != null;
    }

    /** The choice the user picked for the current question, or -1 if not answered yet. */
    int pickedChoice() {
        return pickedChoice == null ? -1 : pickedChoice;
    }

    /**
     * Records the user's choice for the current question and updates that card's progress.
     *
     * @return whether the choice was right
     */
    boolean answer(int choice) {
        Question question = currentQuestion();
        if (isAnswered()) {
            throw new IllegalStateException("This question was already answered.");
        }
        if (choice < 0 || choice >= question.choices().size()) {
            throw new IllegalArgumentException("There is no choice " + (choice + 1) + ".");
        }
        pickedChoice = choice;
        boolean right = choice == question.rightChoice();
        int index = question.cardIndex();
        beforeAnswer = cards.get(index);
        cards.set(index, beforeAnswer.withQuizAnswer(right, question.choices().get(choice), question.choices()));
        if (right) {
            score++;
        } else {
            misses.add(new Miss(index, question.choices().get(choice)));
        }
        return right;
    }

    /** Whether the current question was answered wrongly and can still be counted as right. */
    boolean canCountAsRight() {
        return isAnswered() && pickedChoice != currentQuestion().rightChoice() && !countedAsRight;
    }

    /**
     * Counts the current wrong answer as right, for when the user says the quiz marked them
     * wrong unfairly (for example, a misclick): the score goes up, the word is no longer a miss,
     * and its progress records a right answer instead.
     */
    void countAsRight() {
        if (!canCountAsRight()) {
            throw new IllegalStateException("Only a wrong answer can be counted as right.");
        }
        QuizSession.Question question = currentQuestion();
        int index = question.cardIndex();
        // It wasn't a mix-up after all: the mix-ups are as if the right answer had been picked.
        List<MixUp> mixUps = Progress.mixUpsAfter(beforeAnswer.mixUps(), true,
                question.choices().get(question.rightChoice()), question.choices());
        cards.set(index, cards.get(index).withLastWrongAnswerCountedRight().withMixUps(mixUps));
        misses.removeLast();
        score++;
        countedAsRight = true;
    }

    /** Moves on to the next question; the current one must be answered first. */
    void next() {
        if (!isAnswered()) {
            throw new IllegalStateException("Answer this question before moving on.");
        }
        position++;
        pickedChoice = null;
        countedAsRight = false;
    }

    int score() {
        return score;
    }

    /** How many questions have been answered so far. */
    int answeredCount() {
        return position + (isAnswered() ? 1 : 0);
    }

    List<Miss> misses() {
        return List.copyOf(misses);
    }

    private static boolean sameWord(QuizChoice one, QuizChoice other) {
        return one.word().equals(other.word()) && one.reading().equals(other.reading());
    }
}
