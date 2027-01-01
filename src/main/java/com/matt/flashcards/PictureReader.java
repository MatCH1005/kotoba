package com.matt.flashcards;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javafx.scene.image.Image;
import javafx.scene.image.PixelReader;
import javax.imageio.ImageIO;

/**
 * Reads the Japanese text in a picture (a screenshot or photo) with Windows' built-in text
 * recognition (OCR), which works offline and needs no account. Windows needs its Japanese
 * language support for this; most computers with Japanese added in Settings have it.
 */
final class PictureReader {

    /** Pictures bigger than this are refused rather than tying the computer up. */
    static final long MAX_FILE_BYTES = 25L * 1024 * 1024;

    /**
     * Opens the picture with Windows' image decoder and runs Japanese text recognition on it,
     * printing one recognized line per output line. The picture's path comes through the input.
     */
    private static final String RECOGNIZE = """
            $ErrorActionPreference = 'Stop'
            [Console]::InputEncoding = [Text.Encoding]::UTF8
            [Console]::OutputEncoding = [Text.Encoding]::UTF8
            Add-Type -AssemblyName System.Runtime.WindowsRuntime
            $asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
                $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and
                $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
            function Await($operation, [Type] $type) {
                $task = $asTask.MakeGenericMethod($type).Invoke($null, @($operation))
                $task.Wait(-1) | Out-Null
                $task.Result
            }
            [Windows.Storage.StorageFile, Windows.Storage, ContentType = WindowsRuntime] | Out-Null
            [Windows.Media.Ocr.OcrEngine, Windows.Foundation, ContentType = WindowsRuntime] | Out-Null
            [Windows.Graphics.Imaging.BitmapDecoder, Windows.Graphics, ContentType = WindowsRuntime] | Out-Null
            [Windows.Globalization.Language, Windows.Globalization, ContentType = WindowsRuntime] | Out-Null
            $engine = [Windows.Media.Ocr.OcrEngine]::TryCreateFromLanguage([Windows.Globalization.Language]::new('ja'))
            if ($null -eq $engine) { exit 3 }
            $path = [Console]::In.ReadToEnd().Trim()
            $file = Await ([Windows.Storage.StorageFile]::GetFileFromPathAsync($path)) ([Windows.Storage.StorageFile])
            $stream = Await ($file.OpenAsync([Windows.Storage.FileAccessMode]::Read)) ([Windows.Storage.Streams.IRandomAccessStream])
            $decoder = Await ([Windows.Graphics.Imaging.BitmapDecoder]::CreateAsync($stream)) ([Windows.Graphics.Imaging.BitmapDecoder])
            $bitmap = Await ($decoder.GetSoftwareBitmapAsync()) ([Windows.Graphics.Imaging.SoftwareBitmap])
            $result = Await ($engine.RecognizeAsync($bitmap)) ([Windows.Media.Ocr.OcrResult])
            $result.Lines | ForEach-Object { $_.Text }
            """;

    private PictureReader() {
    }

    /**
     * The Japanese text in the picture at {@code picture}, one line per line of text, or ""
     * if none was found.
     *
     * @throws IOException with a message for the user if the picture can't be read
     */
    static String read(Path picture) throws IOException {
        if (!Files.isRegularFile(picture)) {
            throw new IOException(Text.get("picture.notFound"));
        }
        if (Files.size(picture) > MAX_FILE_BYTES) {
            throw new IOException(Text.get("picture.tooBig"));
        }
        try {
            return clean(PowerShellScript.run(RECOGNIZE, picture.toAbsolutePath().toString()));
        } catch (PowerShellScript.ExitCodeException e) {
            if (e.exitCode() == 3) {
                throw new IOException(Text.get("picture.noJapaneseOcr"), e);
            }
            throw new IOException(Text.get("picture.unreadable"), e);
        }
    }

    /** Saves a pasted picture as a PNG file, so Windows can read it like a picture file. */
    static Path saveAsTemporaryPng(Image image) throws IOException {
        int width = (int) image.getWidth();
        int height = (int) image.getHeight();
        PixelReader pixels = image.getPixelReader();
        if (pixels == null || width == 0 || height == 0) {
            throw new IOException(Text.get("picture.empty"));
        }
        BufferedImage copy = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                copy.setRGB(x, y, pixels.getArgb(x, y));
            }
        }
        Path file = Files.createTempFile("japanese-flashcards-picture", ".png");
        file.toFile().deleteOnExit();
        ImageIO.write(copy, "png", file.toFile());
        return file;
    }

    /**
     * Windows' recognizer puts a space between Japanese characters (今 日 は); this removes
     * spaces between Japanese characters and Japanese punctuation, keeps spaces between English
     * words, and drops empty lines.
     */
    static String clean(String recognized) {
        StringBuilder text = new StringBuilder();
        for (String line : recognized.lines().map(String::strip).filter(line -> !line.isEmpty()).toList()) {
            StringBuilder cleaned = new StringBuilder();
            for (int i = 0; i < line.length(); i++) {
                char c = line.charAt(i);
                if (c == ' ' && i > 0 && i + 1 < line.length()
                        && (isJapaneseText(line.charAt(i - 1)) || isJapaneseText(line.charAt(i + 1)))) {
                    continue;
                }
                cleaned.append(c);
            }
            if (!text.isEmpty()) {
                text.append('\n');
            }
            text.append(cleaned);
        }
        return text.toString();
    }

    /** Japanese characters and Japanese punctuation such as 、。「」！？. */
    private static boolean isJapaneseText(char c) {
        return TranslationDirection.isJapanese(c) || (c >= '　' && c <= '〿') || (c >= '＀' && c <= '￯');
    }
}
