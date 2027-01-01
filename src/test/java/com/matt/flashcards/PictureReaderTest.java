package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PictureReaderTest {

    @TempDir
    Path folder;

    @Test
    void joinsTheJapaneseCharactersWindowsSeparatesWithSpaces() {
        // Exactly what Windows' recognizer returned for a screenshot of these two lines.
        String recognized = "今 日 は 友 達 と ラ ー メ ン を 食 べ た 。\n明 日 も ゲ ー ム し よ う !\n";

        assertEquals("今日は友達とラーメンを食べた。\n明日もゲームしよう!", PictureReader.clean(recognized));
    }

    @Test
    void keepsSpacesBetweenEnglishWordsAndDropsEmptyLines() {
        assertEquals("Level up\nレベルアップ", PictureReader.clean("Level up\n\n  レ ベ ル ア ッ プ  "));
    }

    @Test
    void aPictureWithNoTextGivesNothing() {
        assertEquals("", PictureReader.clean(""));
    }

    @Test
    void readsJapaneseFromARealPictureWithWindowsRecognition() throws IOException {
        assumeTrue(System.getProperty("os.name").startsWith("Windows"), "Windows' text recognition is Windows-only");
        BufferedImage picture = new BufferedImage(900, 120, BufferedImage.TYPE_INT_RGB);
        Graphics2D drawing = picture.createGraphics();
        drawing.setColor(Color.WHITE);
        drawing.fillRect(0, 0, 900, 120);
        drawing.setColor(Color.BLACK);
        drawing.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        drawing.setFont(new Font("Yu Gothic UI", Font.PLAIN, 48));
        drawing.drawString("明日は学校に行きます", 20, 80);
        drawing.dispose();
        Path file = folder.resolve("sentence.png");
        ImageIO.write(picture, "png", file.toFile());

        String text;
        try {
            text = PictureReader.read(file);
        } catch (IOException e) {
            // Computers without Japanese recognition installed can't run this check.
            assumeTrue(!e.getMessage().startsWith("Windows can't read Japanese"), e.getMessage());
            throw e;
        }

        assertEquals("明日は学校に行きます", text);
    }

    @Test
    void aMissingPictureIsExplainedWithoutRunningWindowsRecognition() {
        IOException problem = assertThrows(IOException.class, () -> PictureReader.read(folder.resolve("gone.png")));

        assertEquals("That picture couldn't be found.", problem.getMessage());
    }
}
