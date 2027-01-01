package com.matt.flashcards;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.TimeUnit;

/**
 * Runs a short Windows PowerShell script, for the Windows features Java can't reach by itself:
 * encrypting the API key with the user's Windows account, and the Japanese text-to-speech voice.
 */
final class PowerShellScript {

    private PowerShellScript() {
    }

    /**
     * Starts {@code script}, writes {@code input} to it (so secrets never appear in the command
     * line), and returns the running process.
     */
    static Process start(String script, String input) throws IOException {
        // An encoded command avoids every quoting problem: PowerShell expects it in UTF-16LE.
        String encoded = Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
        Process process = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive",
                "-ExecutionPolicy", "Bypass", "-EncodedCommand", encoded)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
        try (OutputStream stdin = process.getOutputStream()) {
            stdin.write(input.getBytes(StandardCharsets.UTF_8));
        }
        return process;
    }

    /** Runs {@code script} with {@code input} and returns what it printed, without the final line break. */
    static String run(String script, String input) throws IOException {
        Process process = start(script, input);
        try (InputStream stdout = process.getInputStream()) {
            String output = new String(stdout.readAllBytes(), StandardCharsets.UTF_8);
            if (!process.waitFor(30, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IOException("PowerShell took too long.");
            }
            if (process.exitValue() != 0) {
                throw new ExitCodeException(process.exitValue());
            }
            return output.strip();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            throw new IOException("Stopped while waiting for PowerShell.", e);
        }
    }

    /** A script that ended with an exit code other than 0, which some scripts use to say why. */
    static final class ExitCodeException extends IOException {

        private static final long serialVersionUID = 1L;
        private final int exitCode;

        ExitCodeException(int exitCode) {
            super("PowerShell failed with exit code " + exitCode + ".");
            this.exitCode = exitCode;
        }

        int exitCode() {
            return exitCode;
        }
    }
}
