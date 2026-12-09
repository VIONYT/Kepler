/*
Copyright 2009-2016 Igor Polevoy

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
*/
package org.alexdev.http.kepler.util;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.SecureRandom;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Simple image captcha (no external service): random text, drawn as a PNG with rotated letters and noise lines.
 *
 * @author Igor Polevoy
 */
public class Captcha {
    private static final int WIDTH = 200;
    private static final int HEIGHT = 50;
    private static final int FONT_SIZE = 45;
    private static final int ROTATION_AMPLITUDE = 15;
    private static final int SCALE_AMPLITUDE = 15;

    // No look-alikes (0/o, 1/l/i)
    private static final char[] CHARACTERS = "abcdefghjkmnpqrstuvwxyz23456789".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    /**
     * Generate random captcha text.
     *
     * @param length the amount of characters
     * @return lowercase text
     */
    public static String generateText(int length) {
        char[] text = new char[length];

        for (int i = 0; i < length; i++) {
            text[i] = CHARACTERS[RANDOM.nextInt(CHARACTERS.length)];
        }

        return new String(text);
    }

    /**
     * Draw the text as a PNG image.
     *
     * @param text the captcha text
     * @return the PNG bytes
     */
    public static byte[] generateImage(String text) throws IOException {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2d = image.createGraphics();
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2d.setBackground(Color.WHITE);
        g2d.setColor(Color.BLACK);
        g2d.clearRect(0, 0, WIDTH, HEIGHT);

        var random = ThreadLocalRandom.current();

        for (int i = 0; i < 8; i++) {
            g2d.drawLine(random.nextInt(WIDTH), random.nextInt(HEIGHT), random.nextInt(WIDTH), random.nextInt(HEIGHT));
        }

        int xPos = 10;

        for (char ch : text.toCharArray()) {
            int charMaxWidth = (WIDTH - 20) / text.length();
            drawCharacter(g2d, ch, xPos, charMaxWidth);
            xPos += charMaxWidth;
        }

        g2d.dispose();

        ByteArrayOutputStream bout = new ByteArrayOutputStream();
        ImageIO.write(image, "png", bout);
        return bout.toByteArray();
    }

    private static void drawCharacter(Graphics2D g2d, char ch, int x, int boxWidth) {
        var random = ThreadLocalRandom.current();
        double degree = (random.nextDouble() * ROTATION_AMPLITUDE * 2) - ROTATION_AMPLITUDE;
        double scale = 1 - (random.nextDouble() * SCALE_AMPLITUDE / 100);

        Graphics2D cg2d = (Graphics2D) g2d.create();
        cg2d.setFont(new Font(Font.SANS_SERIF, random.nextBoolean() ? Font.PLAIN : Font.BOLD, FONT_SIZE));
        cg2d.translate(x + (boxWidth / 2), HEIGHT / 2);
        cg2d.rotate(degree * Math.PI / 90);
        cg2d.scale(scale, scale);

        FontMetrics fm = cg2d.getFontMetrics();
        int charWidth = fm.charWidth(ch);
        int charHeight = fm.getAscent() + fm.getDescent();

        cg2d.drawString(String.valueOf(ch), -(charWidth / 2), fm.getAscent() - (charHeight / 2));
        cg2d.dispose();
    }
}
