package com.matt.flashcards;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;

/**
 * Keeps the user's Anthropic API key on this computer only, in the app's folder in their home
 * folder (never in the project, so it can't end up on GitHub). The key is encrypted before it is
 * saved, so the file is useless if copied to another computer or Windows account.
 */
final class ApiKeyStore {

    /** Encrypts and decrypts the saved key; Windows' data protection in the app, a stand-in in tests. */
    interface Protector {

        String protect(String secret) throws IOException;

        String unprotect(String protectedText) throws IOException;
    }

    /**
     * Windows' data protection (DPAPI) for the current user: only this Windows account on this
     * computer can decrypt what it encrypts. The key goes to PowerShell through its input, not
     * its command line, so other programs can't see it in the process list.
     */
    static final Protector WINDOWS_ACCOUNT = new Protector() {
        @Override
        public String protect(String secret) throws IOException {
            return PowerShellScript.run("""
                    Add-Type -AssemblyName System.Security
                    $secret = [Console]::In.ReadToEnd()
                    $bytes = [Text.Encoding]::UTF8.GetBytes($secret)
                    $sealed = [Security.Cryptography.ProtectedData]::Protect($bytes, $null, 'CurrentUser')
                    [Convert]::ToBase64String($sealed)""", secret);
        }

        @Override
        public String unprotect(String protectedText) throws IOException {
            return PowerShellScript.run("""
                    Add-Type -AssemblyName System.Security
                    $sealed = [Convert]::FromBase64String([Console]::In.ReadToEnd().Trim())
                    $bytes = [Security.Cryptography.ProtectedData]::Unprotect($sealed, $null, 'CurrentUser')
                    [Text.Encoding]::UTF8.GetString($bytes)""", protectedText);
        }
    };

    private final Path file;
    private final Protector protector;
    /** The key once loaded or saved, so it is only decrypted once. */
    private String key;

    ApiKeyStore(Path file, Protector protector) {
        this.file = file;
        this.protector = protector;
    }

    static ApiKeyStore inHomeFolder() {
        return new ApiKeyStore(Path.of(System.getProperty("user.home"), ".japanese-flashcards", "claude-key.dat"),
                WINDOWS_ACCOUNT);
    }

    /** Whether a key is saved. Quick: it doesn't decrypt the key. */
    synchronized boolean hasKey() {
        return key != null || Files.exists(file);
    }

    /** The saved key, or empty if there isn't one. Slow the first time (it decrypts the key), so call it off the UI thread. */
    synchronized Optional<String> key() throws IOException {
        if (key == null && Files.exists(file)) {
            String saved = Files.readString(file, StandardCharsets.UTF_8);
            try {
                key = protector.unprotect(saved);
            } catch (IOException e) {
                throw new IOException(Text.get("apiKey.unreadable"), e);
            }
        }
        return Optional.ofNullable(key);
    }

    /**
     * Encrypts and saves {@code newKey}, replacing any saved key.
     *
     * @throws IllegalArgumentException if it doesn't look like an Anthropic API key
     */
    synchronized void save(String newKey) throws IOException {
        String cleaned = check(newKey);
        Files.createDirectories(file.getParent());
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temporary, protector.protect(cleaned), StandardCharsets.UTF_8);
        Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        key = cleaned;
    }

    synchronized void remove() throws IOException {
        Files.deleteIfExists(file);
        key = null;
    }

    /** {@code newKey} without surrounding spaces, if it looks like an Anthropic API key. */
    static String check(String newKey) {
        String cleaned = newKey == null ? "" : newKey.strip();
        if (cleaned.isEmpty()) {
            throw new IllegalArgumentException(Text.get("apiKey.empty"));
        }
        if (!cleaned.startsWith("sk-ant-") || cleaned.chars().anyMatch(Character::isWhitespace)) {
            throw new IllegalArgumentException(Text.get("apiKey.wrongShape"));
        }
        return cleaned;
    }

    /** {@code key} with most of it hidden, such as "sk-ant-…x7Qa", to show which key is saved. */
    static String masked(String key) {
        return key.length() <= 11 ? "sk-ant-…" : "sk-ant-…" + key.substring(key.length() - 4);
    }
}
