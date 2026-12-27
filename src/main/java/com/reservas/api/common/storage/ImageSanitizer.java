package com.reservas.api.common.storage;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Iterator;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.springframework.stereotype.Component;

import com.reservas.api.common.exception.BusinessRuleException;

/**
 * Accepts only real JPG/PNG images and re-encodes them.
 * The type is detected from the content (magic bytes), never from the file name or the header sent by the client.
 * Re-encoding drops every metadata block, including the GPS location written by phones,
 * and anything hidden after the image data.
 */
@Component
public class ImageSanitizer {

    /** Images larger than this are rejected before decoding (protects memory against "image bombs"). */
    static final long MAX_PIXELS = 40_000_000L;

    private static final byte[] JPEG_MAGIC = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] PNG_MAGIC = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

    public SanitizedImage sanitize(byte[] content) {
        return sanitize(content, Integer.MAX_VALUE);
    }

    /** Same, and shrinks it to fit in a square of that side. A smaller one keeps its size. */
    public SanitizedImage sanitize(byte[] content, int maxSide) {
        return sanitize(content, maxSide, detect(content));
    }

    /** Same, and always answers a JPG, much lighter for photos. What was transparent becomes white. */
    public SanitizedImage sanitizeAsJpeg(byte[] content, int maxSide) {
        detect(content);
        return sanitize(content, maxSide, ImageFormat.JPEG);
    }

    private static SanitizedImage sanitize(byte[] content, int maxSide, ImageFormat output) {
        BufferedImage image = shrink(decode(content), maxSide);
        return new SanitizedImage(encode(image, output), output.contentType, output.extension);
    }

    private static ImageFormat detect(byte[] content) {
        if (startsWith(content, JPEG_MAGIC)) {
            return ImageFormat.JPEG;
        }
        if (startsWith(content, PNG_MAGIC)) {
            return ImageFormat.PNG;
        }
        throw new BusinessRuleException("Solo se aceptan fotos JPG o PNG.");
    }

    private static BufferedImage decode(byte[] content) {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(content))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw unreadable();
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                if (pixels <= 0 || pixels > MAX_PIXELS) {
                    throw new BusinessRuleException("La foto tiene una resolución demasiado grande.");
                }
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof BusinessRuleException business) {
                throw business;
            }
            throw unreadable();
        }
    }

    /** Halves it step by step: in a single step a big image loses its thin lines. */
    private static BufferedImage shrink(BufferedImage image, int maxSide) {
        int longest = Math.max(image.getWidth(), image.getHeight());
        if (longest <= maxSide) {
            return image;
        }
        int nextLongest = Math.max(maxSide, longest / 2);
        double scale = (double) nextLongest / longest;
        int width = Math.max(1, (int) Math.round(image.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(image.getHeight() * scale));
        BufferedImage smaller = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = smaller.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(image, 0, 0, width, height, null);
        } finally {
            graphics.dispose();
        }
        return shrink(smaller, maxSide);
    }

    private static byte[] encode(BufferedImage image, ImageFormat format) {
        BufferedImage source = format == ImageFormat.JPEG ? withoutAlpha(image) : image;
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try {
            if (!ImageIO.write(source, format.writerName, output)) {
                throw unreadable();
            }
        } catch (IOException e) {
            throw unreadable();
        }
        return output.toByteArray();
    }

    /** The JPEG writer only accepts images without transparency. */
    private static BufferedImage withoutAlpha(BufferedImage image) {
        if (image.getType() == BufferedImage.TYPE_INT_RGB || image.getType() == BufferedImage.TYPE_3BYTE_BGR) {
            return image;
        }
        BufferedImage rgb = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
        var graphics = rgb.createGraphics();
        try {
            graphics.drawImage(image, 0, 0, java.awt.Color.WHITE, null);
        } finally {
            graphics.dispose();
        }
        return rgb;
    }

    private static boolean startsWith(byte[] content, byte[] prefix) {
        return content != null && content.length >= prefix.length
                && Arrays.equals(content, 0, prefix.length, prefix, 0, prefix.length);
    }

    private static BusinessRuleException unreadable() {
        return new BusinessRuleException("No se pudo leer la foto. Probá con otra imagen JPG o PNG.");
    }

    private enum ImageFormat {
        JPEG("image/jpeg", "jpg", "jpg"),
        PNG("image/png", "png", "png");

        private final String contentType;
        private final String extension;
        private final String writerName;

        ImageFormat(String contentType, String extension, String writerName) {
            this.contentType = contentType;
            this.extension = extension;
            this.writerName = writerName;
        }
    }

    public record SanitizedImage(byte[] content, String contentType, String extension) {
    }
}
