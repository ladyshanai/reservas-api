package com.reservas.api.support;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

import javax.imageio.ImageIO;

/** Small images built in memory for upload tests. */
public final class TestImages {

    /** Text hidden in the photo metadata; it must never reach the stored file. */
    public static final String GPS_MARKER = "GPS-LAT-34.1234-LON-60.5678";

    private TestImages() {
    }

    public static byte[] png() {
        return encode("png");
    }

    /** A JPEG like a phone photo: with an EXIF block (location) and extra bytes hidden after the image end. */
    public static byte[] jpegWithMetadata() {
        byte[] jpeg = encode("jpg");
        byte[] exif = ("Exif\0\0" + GPS_MARKER).getBytes(StandardCharsets.ISO_8859_1);
        int segmentLength = exif.length + 2;
        byte[] trailing = "<?php echo 'hidden'; ?>".getBytes(StandardCharsets.ISO_8859_1);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(jpeg, 0, 2); // SOI
        out.write(0xFF);
        out.write(0xE1); // APP1 (EXIF)
        out.write(segmentLength >> 8);
        out.write(segmentLength & 0xFF);
        out.writeBytes(exif);
        out.write(jpeg, 2, jpeg.length - 2);
        out.writeBytes(trailing);
        return out.toByteArray();
    }

    private static byte[] encode(String format) {
        BufferedImage image = new BufferedImage(32, 24, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < 32; x++) {
            for (int y = 0; y < 24; y++) {
                image.setRGB(x, y, (x * 8) << 16 | (y * 10) << 8 | 0x40);
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, format, out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }
}
