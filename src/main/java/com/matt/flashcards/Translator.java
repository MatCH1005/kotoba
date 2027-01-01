package com.matt.flashcards;

/** A translation service, such as Claude or MyMemory. */
interface Translator {

    /** Translates {@code text}; the exception's message says what went wrong, for showing to the user. */
    TranslationResult translate(String text, TranslationDirection direction) throws TranslationException;

    /** A translation that failed, with a message written for the user. */
    final class TranslationException extends Exception {

        private static final long serialVersionUID = 1L;

        TranslationException(String message) {
            super(message);
        }

        TranslationException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
