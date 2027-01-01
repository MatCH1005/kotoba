package com.matt.flashcards;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

/**
 * Translation by Claude through Anthropic's API, using the user's own API key. Besides the
 * translation, Claude returns the Japanese in hiragana, a word-by-word breakdown, grammar notes,
 * and casual and polite ways to say it. It answers by "calling" a tool whose inputs are those
 * parts, which makes it reply in a fixed shape the app can read.
 */
final class ClaudeTranslator implements Translator {

    static final String MODEL = "claude-sonnet-5-5";
    /** Longer text takes long to explain word by word, and costs more. */
    static final int MAX_CHARACTERS = 2000;

    private static final URI MESSAGES = URI.create("https://api.anthropic.com/v1/messages");
    private static final URI MODELS = URI.create("https://api.anthropic.com/v1/models?limit=1");
    private static final String API_VERSION = "2023-06-01";
    private static final String TOOL_NAME = "show_translation";
    private static final Gson GSON = new Gson();

    private static final String INSTRUCTIONS = """
            You translate between English and Japanese for a beginner who is learning Japanese.
            Translate naturally, the way a native speaker would really say it, and keep the tone: \
            casual stays casual, polite stays polite. Understand casual conversation, internet and \
            Japanese slang, and gaming terms (such as GG, nerf, carry, ガチャ, 草, 乙, 神ゲー) by \
            their meaning, not word for word, and translate them into what people actually say. \
            Keep explanations short and simple for a beginner. Always answer by calling the \
            show_translation tool.""";

    private final HttpClient http;
    private final String apiKey;

    ClaudeTranslator(HttpClient http, String apiKey) {
        this.http = http;
        this.apiKey = apiKey;
    }

    @Override
    public TranslationResult translate(String text, TranslationDirection direction) throws TranslationException {
        if (text.length() > MAX_CHARACTERS) {
            throw new TranslationException(Text.get("claude.tooLong", MAX_CHARACTERS));
        }
        HttpRequest request = HttpRequest.newBuilder(MESSAGES)
                .timeout(Duration.ofSeconds(90))
                .header("x-api-key", apiKey)
                .header("anthropic-version", API_VERSION)
                .header("content-type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(requestBody(text, direction), StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> response = send(request);
        return parse(response.statusCode(), response.body(), text, direction);
    }

    /**
     * Checks that Anthropic accepts {@code key}, by listing models (which is free).
     *
     * @throws TranslationException if the key isn't accepted or Anthropic can't be reached
     */
    static void checkKey(HttpClient http, String key) throws TranslationException {
        HttpRequest request = HttpRequest.newBuilder(MODELS)
                .timeout(Duration.ofSeconds(20))
                .header("x-api-key", key)
                .header("anthropic-version", API_VERSION)
                .GET()
                .build();
        HttpResponse<String> response = new ClaudeTranslator(http, key).send(request);
        if (response.statusCode() != 200) {
            throw new TranslationException(problem(response.statusCode(), response.body()));
        }
    }

    private HttpResponse<String> send(HttpRequest request) throws TranslationException {
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new TranslationException(Text.get("claude.unreachable"), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TranslationException(Text.get("translation.stopped"), e);
        }
    }

    /** The request sent to Claude. The API key goes in a header, never in here. */
    static String requestBody(String text, TranslationDirection direction) {
        JsonObject body = new JsonObject();
        body.addProperty("model", MODEL);
        body.addProperty("max_tokens", 4096);
        body.addProperty("system", INSTRUCTIONS);

        JsonObject tool = new JsonObject();
        tool.addProperty("name", TOOL_NAME);
        tool.addProperty("description", "Shows the translation and its explanations to the learner.");
        tool.add("input_schema", JsonParser.parseString(TOOL_SCHEMA));
        JsonArray tools = new JsonArray();
        tools.add(tool);
        body.add("tools", tools);

        JsonObject toolChoice = new JsonObject();
        toolChoice.addProperty("type", "tool");
        toolChoice.addProperty("name", TOOL_NAME);
        body.add("tool_choice", toolChoice);

        JsonObject message = new JsonObject();
        message.addProperty("role", "user");
        message.addProperty("content", "Translate this from " + direction.fromName() + " to "
                + direction.toName() + ":\n\n" + text);
        JsonArray messages = new JsonArray();
        messages.add(message);
        body.add("messages", messages);
        return body.toString();
    }

    /** The parts Claude fills in, in the shape the app reads them. */
    private record Reply(
            String translation,
            String japaneseReading,
            List<TranslationResult.VocabularyWord> words,
            List<TranslationResult.GrammarNote> grammar,
            List<TranslationResult.Alternative> alternatives,
            String note) {
    }

    /** The translation in Claude's reply, or an exception explaining why there isn't one. */
    static TranslationResult parse(int httpStatus, String body, String text, TranslationDirection direction)
            throws TranslationException {
        if (httpStatus != 200) {
            throw new TranslationException(problem(httpStatus, body));
        }
        try {
            JsonObject reply = JsonParser.parseString(body).getAsJsonObject();
            if (reply.has("stop_reason") && "max_tokens".equals(reply.get("stop_reason").getAsString())) {
                throw new TranslationException(Text.get("claude.tooLongToExplain"));
            }
            for (JsonElement part : reply.getAsJsonArray("content")) {
                JsonObject block = part.getAsJsonObject();
                if ("tool_use".equals(block.get("type").getAsString())) {
                    Reply filled = GSON.fromJson(block.get("input"), Reply.class);
                    if (filled == null || filled.translation() == null || filled.translation().isBlank()) {
                        break;
                    }
                    return new TranslationResult(text, direction, filled.translation().strip(),
                            TranslationResult.Engine.CLAUDE, filled.japaneseReading(), filled.words(),
                            filled.grammar(), filled.alternatives(), filled.note(), "");
                }
            }
        } catch (JsonParseException | IllegalStateException | NullPointerException | ClassCastException e) {
            throw new TranslationException(Text.get("claude.unexpected"), e);
        }
        throw new TranslationException(Text.get("claude.noTranslation"));
    }

    /** A message for the user about an error reply from Anthropic. */
    static String problem(int httpStatus, String body) {
        String message = "";
        try {
            JsonObject error = JsonParser.parseString(body).getAsJsonObject().getAsJsonObject("error");
            message = error.get("message").getAsString();
        } catch (RuntimeException e) {
            // Not Anthropic's usual error shape; fall back to the HTTP status below.
        }
        return switch (httpStatus) {
            case 401 -> Text.get("claude.badKey");
            case 403 -> Text.get("claude.notAllowed", message).strip();
            case 429 -> Text.get("claude.tooMany");
            case 500, 502, 503, 504, 529 -> Text.get("claude.busy");
            default -> message.toLowerCase(java.util.Locale.ROOT).contains("credit balance")
                    ? Text.get("claude.noCredits")
                    : message.isBlank() ? Text.get("claude.error", httpStatus)
                    : Text.get("claude.errorDetails", httpStatus, message);
        };
    }

    private static final String TOOL_SCHEMA = """
            {
              "type": "object",
              "properties": {
                "translation": {
                  "type": "string",
                  "description": "The natural translation."
                },
                "japaneseReading": {
                  "type": "string",
                  "description": "The Japanese side (the translation when translating into Japanese, otherwise the original text) written entirely in hiragana, with a space between words and before and after particles. Write the particles は, へ and を as those characters. Keep punctuation such as 。、？！. Use ー only for long vowels in loanwords."
                },
                "words": {
                  "type": "array",
                  "description": "Every word or meaningful piece of the Japanese side, in order, including particles and verb endings. Skip punctuation.",
                  "items": {
                    "type": "object",
                    "properties": {
                      "japanese": {"type": "string", "description": "The word as written in the text."},
                      "reading": {"type": "string", "description": "Its reading in hiragana."},
                      "meaning": {"type": "string", "description": "A short English meaning, or the grammar role for particles, such as 'topic marker'."}
                    },
                    "required": ["japanese", "reading", "meaning"]
                  }
                },
                "grammar": {
                  "type": "array",
                  "description": "The 1 to 4 most useful grammar points in the Japanese side, explained for a beginner.",
                  "items": {
                    "type": "object",
                    "properties": {
                      "part": {"type": "string", "description": "The Japanese piece the point is about, such as ている or かもしれない."},
                      "explanation": {"type": "string", "description": "One or two simple sentences explaining it, with what it means here."}
                    },
                    "required": ["part", "explanation"]
                  }
                },
                "alternatives": {
                  "type": "array",
                  "description": "2 or 3 other natural ways to say the same thing in Japanese, including at least one casual and one polite way.",
                  "items": {
                    "type": "object",
                    "properties": {
                      "style": {"type": "string", "description": "A short label such as Casual, Polite, Very polite, or Slang."},
                      "japanese": {"type": "string"},
                      "reading": {"type": "string", "description": "In hiragana, with spaces between words, written like japaneseReading."},
                      "english": {"type": "string", "description": "When you would use it, or how it sounds, in a few words."}
                    },
                    "required": ["style", "japanese", "reading", "english"]
                  }
                },
                "note": {
                  "type": "string",
                  "description": "A short note about slang, gaming terms, or tone in the text, or an empty string if there is nothing worth saying."
                }
              },
              "required": ["translation", "japaneseReading", "words", "grammar", "alternatives", "note"]
            }""";
}
