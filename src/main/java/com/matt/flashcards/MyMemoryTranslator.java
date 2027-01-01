package com.matt.flashcards;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Free basic translation from MyMemory (mymemory.translated.net), which needs no account or key,
 * so the Translate page works for anyone who downloads the app. It allows about 5,000 characters
 * a day and 500 bytes at a time.
 */
final class MyMemoryTranslator implements Translator {

    /** MyMemory translates at most 500 bytes of text at a time (about 160 Japanese characters). */
    static final int MAX_BYTES = 500;

    private final HttpClient http;

    MyMemoryTranslator(HttpClient http) {
        this.http = http;
    }

    @Override
    public TranslationResult translate(String text, TranslationDirection direction) throws TranslationException {
        if (text.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new TranslationException(Text.get("mymemory.tooLong"));
        }
        URI uri = URI.create("https://api.mymemory.translated.net/get?q="
                + URLEncoder.encode(text, StandardCharsets.UTF_8)
                + "&langpair=" + direction.fromCode() + "%7C" + direction.toCode());
        HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(20)).GET().build();
        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new TranslationException(Text.get("mymemory.unreachable"), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TranslationException(Text.get("translation.stopped"), e);
        }
        String translation = parse(response.statusCode(), response.body());
        return TranslationResult.basic(text, direction, translation, TranslationResult.Engine.MYMEMORY);
    }

    /** The translation in MyMemory's reply, or an exception explaining why there isn't one. */
    static String parse(int httpStatus, String body) throws TranslationException {
        JsonObject reply;
        try {
            reply = JsonParser.parseString(body).getAsJsonObject();
        } catch (JsonParseException | IllegalStateException e) {
            throw new TranslationException(Text.get("mymemory.unexpected", httpStatus), e);
        }
        JsonElement quotaFinished = reply.get("quotaFinished");
        if (quotaFinished != null && quotaFinished.isJsonPrimitive() && quotaFinished.getAsBoolean()) {
            throw new TranslationException(Text.get("mymemory.quota"));
        }
        // The status is sometimes a number and sometimes text, such as "403".
        String status = reply.has("responseStatus") && !reply.get("responseStatus").isJsonNull()
                ? reply.get("responseStatus").getAsString() : String.valueOf(httpStatus);
        if (!status.equals("200")) {
            String details = reply.has("responseDetails") && reply.get("responseDetails").isJsonPrimitive()
                    ? reply.get("responseDetails").getAsString() : "";
            throw new TranslationException(details.isBlank() ? Text.get("mymemory.failed")
                    : Text.get("mymemory.failedDetails", details.toLowerCase(java.util.Locale.ROOT).strip()));
        }
        JsonElement data = reply.get("responseData");
        if (data == null || !data.isJsonObject() || !data.getAsJsonObject().has("translatedText")
                || data.getAsJsonObject().get("translatedText").isJsonNull()) {
            throw new TranslationException(Text.get("mymemory.noTranslation"));
        }
        String translation = data.getAsJsonObject().get("translatedText").getAsString().strip();
        if (translation.isEmpty()) {
            throw new TranslationException(Text.get("mymemory.noTranslation"));
        }
        return translation;
    }
}
