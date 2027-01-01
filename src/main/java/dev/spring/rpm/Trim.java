package dev.spring.rpm;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

/** Cuts off the empty part of a picture and puts what is left in the middle of a square. */
final class Trim {
    static byte[] center(byte[] png) {
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
            if (image == null) return png;
            int left = image.getWidth(), top = image.getHeight(), right = -1, bottom = -1;
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    if (image.getRGB(x, y) >>> 24 < 16) continue;
                    left = Math.min(left, x);
                    right = Math.max(right, x);
                    top = Math.min(top, y);
                    bottom = Math.max(bottom, y);
                }
            }
            if (right < 0) return png;
            int width = right - left + 1, height = bottom - top + 1, side = Math.max(width, height);
            BufferedImage result = new BufferedImage(side, side, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    result.setRGB((side - width) / 2 + x, (side - height) / 2 + y, image.getRGB(left + x, top + y));
                }
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(result, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            return png;
        }
    }
}
