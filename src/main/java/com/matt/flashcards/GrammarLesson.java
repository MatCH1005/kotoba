package com.matt.flashcards;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

/**
 * One grammar lesson in the guide: what it covers, a few explained sections with example
 * sentences, a short everyday conversation, check questions, writing practice, and links to
 * learn more. Its questions are its own Check; its extraQuestions only appear in practice and
 * quizzes, so those mix familiar questions with new ones. Lessons are bundled with the app in
 * {@code grammar-lessons.json}; see {@link GrammarGuide}.
 */
record GrammarLesson(
        String id,
        String title,
        String japaneseTitle,
        List<String> points,
        List<Section> sections,
        Conversation conversation,
        List<Question> questions,
        List<WritingPrompt> writing,
        List<GrammarGuide.Link> links,
        List<BuildsOn> buildsOn,
        List<Question> extraQuestions) {

    GrammarLesson {
        // Beginner lessons don't build on anything, so the lessons file leaves this out.
        buildsOn = buildsOn == null ? List.of() : List.copyOf(buildsOn);
        extraQuestions = extraQuestions == null ? List.of() : List.copyOf(extraQuestions);
    }

    /**
     * An earlier lesson this one uses, such as "Uses the て form from N5 lesson 7". Nothing is
     * locked; it's a pointer back for anyone who skipped ahead.
     *
     * @param lesson the earlier lesson's id
     */
    record BuildsOn(String lesson, String note) {
    }

    /**
     * One grammar point explained, with examples.
     *
     * @param explanation paragraphs; ones starting with "• " are shown as points
     */
    record Section(String heading, List<String> explanation, List<Example> examples) {
    }

    /** An example sentence, its reading in hiragana with spaces between words, and its English. */
    record Example(String japanese, String reading, String english) {

        String romaji() {
            return Romaji.of(reading);
        }
    }

    /** A short everyday conversation that uses the lesson's grammar. */
    record Conversation(String situation, List<Line> lines) {
    }

    /** One line of a conversation and who says it. */
    record Line(String speaker, String japanese, String reading, String english) {

        String romaji() {
            return Romaji.of(reading);
        }
    }

    /**
     * A check question. In a prompt, ＿ marks the blank the right choice fills.
     *
     * @param hint what the sentence means, or "" if the prompt is a plain question
     * @param answer which of the choices is right
     */
    record Question(String prompt, String hint, List<String> choices, int answer, String explanation) {

        /**
         * The choices' positions in a random order to show them in. The lessons file lists the
         * right answer first, so showing them as listed would give it away.
         */
        List<Integer> shuffledOrder(Random random) {
            List<Integer> order = new ArrayList<>(IntStream.range(0, choices.size()).boxed().toList());
            Collections.shuffle(order, random);
            return order;
        }
    }

    /** Something to try writing, and an example answer to compare with. */
    record WritingPrompt(String prompt, Example answer) {
    }
}
