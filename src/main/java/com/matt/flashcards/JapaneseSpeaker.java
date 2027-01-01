package com.matt.flashcards;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.CompletableFuture;

/**
 * Reads Japanese aloud with Windows' built-in Japanese voice (such as Haruka), which comes with
 * Windows when Japanese speech is installed. Works offline and needs no account.
 */
final class JapaneseSpeaker {

    private static final String FIND_VOICE = """
            Add-Type -AssemblyName System.Speech
            $speaker = New-Object System.Speech.Synthesis.SpeechSynthesizer
            $voice = $speaker.GetInstalledVoices() | Where-Object { $_.Enabled -and $_.VoiceInfo.Culture.Name -eq 'ja-JP' } | Select-Object -First 1
            """;

    private CompletableFuture<Boolean> available;
    private Process speaking;

    /** Whether a Japanese voice is installed; checked once, in the background. */
    synchronized CompletableFuture<Boolean> available() {
        if (available == null) {
            available = CompletableFuture.supplyAsync(() -> {
                try {
                    return PowerShellScript.run(FIND_VOICE + "if ($voice) { 'yes' } else { 'no' }", "").equals("yes");
                } catch (IOException e) {
                    return false;
                }
            });
        }
        return available;
    }

    /** Starts reading {@code japanese} aloud, stopping anything still being read. */
    synchronized void speak(String japanese) throws IOException {
        stop();
        // The text goes in as Base64 so any characters (quotes, Japanese) reach PowerShell unchanged.
        String text = Base64.getEncoder().encodeToString(japanese.getBytes(StandardCharsets.UTF_8));
        speaking = PowerShellScript.start(FIND_VOICE + """
                $speaker.SelectVoice($voice.VoiceInfo.Name)
                $speaker.Rate = -1
                $speaker.Speak([Text.Encoding]::UTF8.GetString([Convert]::FromBase64String('%s')))
                """.formatted(text), "");
    }

    synchronized void stop() {
        if (speaking != null && speaking.isAlive()) {
            speaking.destroy();
        }
        speaking = null;
    }
}
